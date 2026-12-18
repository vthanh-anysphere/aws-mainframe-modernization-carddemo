package com.example.carddemo.poc.dateinquiry.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;
import com.example.carddemo.poc.dateinquiry.domain.DateReply;
import com.example.carddemo.poc.dateinquiry.domain.ErrorDisplay;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * One task of transaction CDRD (CODATE01) as a use case, with the MQ skeleton of COACCT01: 2100 open the error
 * queue, RETRIEVE the trigger, 2300 open the request queue, 2400 open the reply queue, 3000 get and answer requests
 * with a SYNCPOINT before every get but the first, then 8000 close. MQ-ERR-DISPLAY, the open flags, the queue names
 * and MQ-MSG-COUNT flow through the paragraphs as one value. Every error path ends in 8000-TERMINATION, whose
 * EXEC CICS RETURN ends the task: once a step returns an ended task nothing else runs.
 */
public final class AnswerDateInquiries {

    /** MQ-MSG-COUNT PIC 9(09) (app/app-vsam-mq/cbl/CODATE01.cbl:54); no VALUE clause, zero assumed. */
    static final PicNumber MESSAGE_COUNT = PicNumber.of("9(09)");

    private final TriggerSource trigger;
    private final RequestQueue requests;
    private final ReplyQueue replies;
    private final ErrorQueue errors;
    private final CicsClock clock;
    private final UnitOfWork unitOfWork;
    private final ServiceSettings settings;

    public AnswerDateInquiries(TriggerSource trigger, RequestQueue requests, ReplyQueue replies, ErrorQueue errors,
                               CicsClock clock, UnitOfWork unitOfWork, ServiceSettings settings) {
        this.trigger = trigger;
        this.requests = requests;
        this.replies = replies;
        this.errors = errors;
        this.clock = clock;
        this.unitOfWork = unitOfWork;
        this.settings = settings;
    }

    /** 1000-CONTROL (CODATE01.cbl:127-169). */
    @BusinessRule({"BR-CODATE01-001", "BR-CODATE01-009", "BR-CODATE01-010"})
    public ServiceRun run() {
        List<String> displayed = new ArrayList<>();
        Task t = openErrorQueue(Task.start(), displayed);
        if (!t.ended()) {
            t = retrieveTrigger(t, displayed);
        }
        if (!t.ended()) {
            t = openRequestQueue(t, displayed);
        }
        if (!t.ended()) {
            t = openReplyQueue(t, displayed);
        }
        if (!t.ended()) {
            t = getRequest(t, displayed);
        }
        while (!t.ended() && !t.noMoreMessages()) {
            unitOfWork.commit();
            t = getRequest(t, displayed);
        }
        if (!t.ended()) {
            t = terminate(t, displayed, 0);
        }
        return new ServiceRun(t.error() ? ServiceRun.Ending.STOPPED_ON_ERROR : ServiceRun.Ending.NO_MORE_MESSAGES, displayed,
                t.count().amount().longValueExact());
    }

    /** 2100-OPEN-ERROR-QUEUE (CODATE01.cbl:238-271): a failure is only DISPLAYed, there is no queue to report it to. */
    @BusinessRule("BR-CODATE01-003")
    private Task openErrorQueue(Task t, List<String> displayed) {
        MqOutcome o = errors.open(settings.errorQueue());
        Task after = t.codes(o);
        if (o.ok()) {
            return after.errorQueueOpened();
        }
        Task failed = after.failure(ErrorDisplay.ERROR_QUEUE_OPEN_FAILED, settings.errorQueue());
        displayed.add(failed.display().text());
        return terminate(failed, displayed, 0);
    }

    /** EXEC CICS RETRIEVE INTO(MQTM) (CODATE01.cbl:140-159); the reply queue name is fixed, whatever the requester asks. */
    @BusinessRule({"BR-CODATE01-001", "BR-CODATE01-002"})
    private Task retrieveTrigger(Task t, List<String> displayed) {
        return switch (trigger.retrieve()) {
            case TriggerResult.Retrieved r -> t.withQueues(r.requestQueue(), settings.replyQueue());
            case TriggerResult.Failed f -> fail(t.withError(t.display().withTriggerFailure(f.resp(), f.resp2())), displayed);
        };
    }

    /** 2300-OPEN-INPUT-QUEUE (CODATE01.cbl:171-202). */
    @BusinessRule("BR-CODATE01-003")
    private Task openRequestQueue(Task t, List<String> displayed) {
        MqOutcome o = requests.open(t.requestQueue());
        Task after = t.codes(o);
        return o.ok() ? after.requestQueueOpened() : fail(after.failure(ErrorDisplay.INPUT_QUEUE_OPEN_FAILED, t.requestQueue()), displayed);
    }

    /** 2400-OPEN-OUTPUT-QUEUE (CODATE01.cbl:204-236). */
    @BusinessRule("BR-CODATE01-003")
    private Task openReplyQueue(Task t, List<String> displayed) {
        MqOutcome o = replies.open(t.replyQueue());
        Task after = t.codes(o);
        return o.ok() ? after.replyQueueOpened() : fail(after.failure(ErrorDisplay.REPLY_QUEUE_OPEN_FAILED, t.replyQueue()), displayed);
    }

    /** 3000-GET-REQUEST (CODATE01.cbl:283-337): the counter is added to only after the request was answered. */
    @BusinessRule("BR-CODATE01-009")
    private Task getRequest(Task t, List<String> displayed) {
        return switch (requests.receive(settings.waitInterval())) {
            case GetResult.Received r -> {
                Task answered = processRequestReply(t.codes(r.outcome()), r.message(), displayed);
                yield answered.ended() ? answered : answered.counted();
            }
            case GetResult.NoMessage none -> t.noMore();
            case GetResult.Failed f -> fail(t.codes(f.outcome()).failure(ErrorDisplay.GET_FAILED, t.requestQueue()), displayed);
        };
    }

    /**
     * 4000-PROCESS-REQUEST-REPLY (CODATE01.cbl:339-364). The request body is never looked at: any message, empty or
     * not, gets the date and time of the moment it is processed.
     */
    @BusinessRule({"BR-CODATE01-004", "BR-CODATE01-005"})
    private Task processRequestReply(Task t, RequestMessage message, List<String> displayed) {
        return putReply(t, DateReply.of(clock.askTime(), settings.timeSeparator()), message, displayed);
    }

    /** 4100-PUT-REPLY (CODATE01.cbl:366-403): the request's message id and correlation id go back unchanged. */
    @BusinessRule("BR-CODATE01-007")
    private Task putReply(Task t, String reply, RequestMessage request, List<String> displayed) {
        MqOutcome o = replies.send(new ReplyMessage(reply, request.messageId(), request.correlationId()));
        Task sent = t.codes(o);
        return o.ok() ? sent : fail(sent.failure(ErrorDisplay.PUT_FAILED, t.replyQueue()), displayed);
    }

    /** PERFORM 9000-ERROR then PERFORM 8000-TERMINATION, the tail of every error path. */
    private Task fail(Task t, List<String> displayed) {
        Task reported = sendError(t, displayed, 0);
        return reported.ended() ? reported : terminate(reported, displayed, 0);
    }

    /**
     * 9000-ERROR (CODATE01.cbl:405-441). When the error record cannot be put, MQ-ERR-DISPLAY is DISPLAYed and
     * 8000-TERMINATION runs at {@code depth}.
     */
    @BusinessRule("BR-CODATE01-008")
    private Task sendError(Task t, List<String> displayed, int depth) {
        MqOutcome o = errors.send(t.display().errorRecord());
        Task sent = t.codes(o);
        if (o.ok()) {
            return sent;
        }
        Task failed = sent.failure(ErrorDisplay.PUT_FAILED, settings.errorQueue());
        displayed.add(failed.display().text());
        return terminate(failed, displayed, depth);
    }

    /**
     * 8000-TERMINATION and 5000/5100/5200 (CODATE01.cbl:442-523). {@code depth} counts the 8000-TERMINATION
     * performs already active: a close failure performs it again with every open flag still set.
     */
    @BusinessRule("BR-CODATE01-011")
    private Task terminate(Task t, List<String> displayed, int depth) {
        if (depth > 1) {
            throw new ShutdownRestartException(t.display().text());
        }
        Task current = t;
        if (current.requestQueueOpen()) {
            MqOutcome o = requests.close();
            current = current.codes(o);
            if (!o.ok()) {
                return terminate(current.failure(ErrorDisplay.CLOSE_FAILED, current.requestQueue()), displayed, depth + 1);
            }
        }
        if (current.replyQueueOpen()) {
            MqOutcome o = replies.close();
            current = current.codes(o);
            if (!o.ok()) {
                // 5100 reports INPUT-QUEUE-NAME, not the reply queue (CODATE01.cbl:496).
                return terminate(current.failure(ErrorDisplay.CLOSE_FAILED, current.requestQueue()), displayed, depth + 1);
            }
        }
        if (current.errorQueueOpen()) {
            MqOutcome o = errors.close();
            current = current.codes(o);
            if (!o.ok()) {
                Task reported = sendError(current.failure(ErrorDisplay.CLOSE_FAILED, settings.errorQueue()), displayed, depth + 1);
                return reported.ended() ? reported : terminate(reported, displayed, depth + 1);
            }
        }
        return current.end();
    }

    /**
     * The working storage of one task. The open flags are named after the queues they track; the legacy names are
     * swapped (REPLY-QUEUE-OPEN tracks the request queue, RESP-QUEUE-OPEN the reply queue).
     */
    private record Task(ErrorDisplay display, boolean requestQueueOpen, boolean replyQueueOpen, boolean errorQueueOpen,
                        String requestQueue, String replyQueue, Money count, boolean noMoreMessages, boolean error, boolean ended) {

        static Task start() {
            return new Task(ErrorDisplay.initial(), false, false, false, "", "", Money.zero(MESSAGE_COUNT), false, false, false);
        }

        Task codes(MqOutcome o) {
            return withDisplay(display.withCodes(o.completionCode(), o.reasonCode()), error);
        }

        Task failure(String returnMessage, String queueName) {
            return withError(display.withFailure(returnMessage, queueName));
        }

        Task withError(ErrorDisplay d) {
            return withDisplay(d, true);
        }

        private Task withDisplay(ErrorDisplay d, boolean failed) {
            return new Task(d, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, count, noMoreMessages, failed, ended);
        }

        Task errorQueueOpened() {
            return new Task(display, requestQueueOpen, replyQueueOpen, true, requestQueue, replyQueue, count, noMoreMessages, error, ended);
        }

        Task requestQueueOpened() {
            return new Task(display, true, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, count, noMoreMessages, error, ended);
        }

        Task replyQueueOpened() {
            return new Task(display, requestQueueOpen, true, errorQueueOpen, requestQueue, replyQueue, count, noMoreMessages, error, ended);
        }

        Task withQueues(String request, String reply) {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, request, reply, count, noMoreMessages, error, ended);
        }

        /** ADD 1 TO MQ-MSG-COUNT, no ON SIZE ERROR. */
        Task counted() {
            Money next = MESSAGE_COUNT.store(count.amount().add(BigDecimal.ONE), CobolRounding.TRUNCATION);
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, next, noMoreMessages, error, ended);
        }

        Task noMore() {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, count, true, error, ended);
        }

        Task end() {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, count, noMoreMessages, error, true);
        }
    }
}
