package com.example.carddemo.poc.accountinquiry.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;
import com.example.carddemo.poc.accountinquiry.domain.AccountInquiryRequest;
import com.example.carddemo.poc.accountinquiry.domain.AccountReplies;
import com.example.carddemo.poc.accountinquiry.domain.ErrorDisplay;
import com.example.carddemo.poc.accountinquiry.domain.RequestBuffer;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * One task of transaction CDRA (COACCT01) as a use case. The paragraphs keep their legacy order: 2100 open the
 * error queue, RETRIEVE the trigger, 2300 open the request queue, 2400 open the reply queue, 3000 get and answer
 * requests with a SYNCPOINT before every get but the first, then 8000 close. The working storage the paragraphs
 * share (MQ-ERR-DISPLAY, the open flags, queue names, MQ-BUFFER, MQ-MSG-COUNT) flows through them as one value.
 * Every error path ends in 8000-TERMINATION, whose EXEC CICS RETURN ends the task: once a step returns an ended
 * task nothing else runs.
 */
public final class AnswerAccountInquiries {

    /** MQ-MSG-COUNT PIC 9(09) (app/app-vsam-mq/cbl/COACCT01.cbl:54); no VALUE clause, zero assumed. */
    static final PicNumber MESSAGE_COUNT = PicNumber.of("9(09)");

    private final TriggerSource trigger;
    private final RequestQueue requests;
    private final ReplyQueue replies;
    private final ErrorQueue errors;
    private final AccountFile accounts;
    private final UnitOfWork unitOfWork;
    private final ServiceSettings settings;

    public AnswerAccountInquiries(TriggerSource trigger, RequestQueue requests, ReplyQueue replies, ErrorQueue errors,
                                  AccountFile accounts, UnitOfWork unitOfWork, ServiceSettings settings) {
        this.trigger = trigger;
        this.requests = requests;
        this.replies = replies;
        this.errors = errors;
        this.accounts = accounts;
        this.unitOfWork = unitOfWork;
        this.settings = settings;
    }

    /** 1000-CONTROL (COACCT01.cbl:178-220). */
    @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-013", "BR-COACCT01-014"})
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

    /** 2100-OPEN-ERROR-QUEUE (COACCT01.cbl:288-322): a failure is only DISPLAYed, there is no queue to report it to. */
    @BusinessRule("BR-COACCT01-003")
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

    /** EXEC CICS RETRIEVE INTO(MQTM) (COACCT01.cbl:191-210); the reply queue name is fixed, whatever the requester asks. */
    @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-002"})
    private Task retrieveTrigger(Task t, List<String> displayed) {
        return switch (trigger.retrieve()) {
            case TriggerResult.Retrieved r -> t.withQueues(r.requestQueue(), settings.replyQueue());
            case TriggerResult.Failed f -> fail(t.withError(t.display().withTriggerFailure(f.resp(), f.resp2())), displayed);
        };
    }

    /** 2300-OPEN-INPUT-QUEUE (COACCT01.cbl:222-252). */
    @BusinessRule("BR-COACCT01-003")
    private Task openRequestQueue(Task t, List<String> displayed) {
        MqOutcome o = requests.open(t.requestQueue());
        Task after = t.codes(o);
        return o.ok() ? after.requestQueueOpened() : fail(after.failure(ErrorDisplay.INPUT_QUEUE_OPEN_FAILED, t.requestQueue()), displayed);
    }

    /** 2400-OPEN-OUTPUT-QUEUE (COACCT01.cbl:254-287). */
    @BusinessRule("BR-COACCT01-003")
    private Task openReplyQueue(Task t, List<String> displayed) {
        MqOutcome o = replies.open(t.replyQueue());
        Task after = t.codes(o);
        return o.ok() ? after.replyQueueOpened() : fail(after.failure(ErrorDisplay.REPLY_QUEUE_OPEN_FAILED, t.replyQueue()), displayed);
    }

    /** 3000-GET-REQUEST (COACCT01.cbl:332-387): the counter is added to only after the request was answered. */
    @BusinessRule({"BR-COACCT01-004", "BR-COACCT01-013"})
    private Task getRequest(Task t, List<String> displayed) {
        return switch (requests.receive(settings.waitInterval())) {
            case GetResult.Received r -> {
                Task received = t.codes(r.outcome()).withBuffer(t.buffer().receive(r.message().body()));
                Task answered = processRequestReply(received, r.message(), displayed);
                yield answered.ended() ? answered : answered.counted();
            }
            case GetResult.NoMessage none -> t.noMore();
            case GetResult.Failed f -> fail(t.codes(f.outcome()).failure(ErrorDisplay.GET_FAILED, t.requestQueue()), displayed);
        };
    }

    /** 4000-PROCESS-REQUEST-REPLY (COACCT01.cbl:390-460). */
    @BusinessRule({"BR-COACCT01-005", "BR-COACCT01-006", "BR-COACCT01-009", "BR-COACCT01-010"})
    private Task processRequestReply(Task t, RequestMessage message, List<String> displayed) {
        AccountInquiryRequest request = AccountInquiryRequest.from(t.buffer());
        if (!request.isAccountInquiry()) {
            return putReply(t, AccountReplies.invalidRequest(request), message, displayed);
        }
        return switch (accounts.read(request.accountId())) {
            case AccountRead.Found f -> putReply(t, AccountReplies.found(f.account()), message, displayed);
            case AccountRead.NotFound nf -> putReply(t, AccountReplies.notFound(request), message, displayed);
            case AccountRead.Failed x -> fail(t.withError(t.display().withCodes(x.resp(), x.resp2())
                    .withFailure(ErrorDisplay.ACCOUNT_READ_FAILED, t.requestQueue())), displayed);
        };
    }

    /** 4100-PUT-REPLY (COACCT01.cbl:462-499): the request's message id and correlation id go back unchanged. */
    @BusinessRule("BR-COACCT01-011")
    private Task putReply(Task t, String reply, RequestMessage request, List<String> displayed) {
        MqOutcome o = replies.send(new ReplyMessage(reply, request.messageId(), request.correlationId()));
        Task sent = t.withBuffer(t.buffer().afterSend(reply)).codes(o);
        return o.ok() ? sent : fail(sent.failure(ErrorDisplay.PUT_FAILED, t.replyQueue()), displayed);
    }

    /** PERFORM 9000-ERROR then PERFORM 8000-TERMINATION, the tail of every error path. */
    private Task fail(Task t, List<String> displayed) {
        Task reported = sendError(t, displayed, 0);
        return reported.ended() ? reported : terminate(reported, displayed, 0);
    }

    /**
     * 9000-ERROR (COACCT01.cbl:501-537). When the error record cannot be put, MQ-ERR-DISPLAY is DISPLAYed and
     * 8000-TERMINATION runs at {@code depth}.
     */
    @BusinessRule("BR-COACCT01-012")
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
     * 8000-TERMINATION and 5000/5100/5200 (COACCT01.cbl:538-619). {@code depth} counts the 8000-TERMINATION
     * performs already active: a close failure performs it again with every open flag still set.
     */
    @BusinessRule("BR-COACCT01-015")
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
                // 5100 reports INPUT-QUEUE-NAME, not the reply queue (COACCT01.cbl:592).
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
                        String requestQueue, String replyQueue, RequestBuffer buffer, Money count, boolean noMoreMessages,
                        boolean error, boolean ended) {

        static Task start() {
            return new Task(ErrorDisplay.initial(), false, false, false, "", "", RequestBuffer.initial(), Money.zero(MESSAGE_COUNT),
                    false, false, false);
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
            return new Task(d, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, buffer, count,
                    noMoreMessages, failed, ended);
        }

        Task errorQueueOpened() {
            return new Task(display, requestQueueOpen, replyQueueOpen, true, requestQueue, replyQueue, buffer, count,
                    noMoreMessages, error, ended);
        }

        Task requestQueueOpened() {
            return new Task(display, true, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, buffer, count,
                    noMoreMessages, error, ended);
        }

        Task replyQueueOpened() {
            return new Task(display, requestQueueOpen, true, errorQueueOpen, requestQueue, replyQueue, buffer, count,
                    noMoreMessages, error, ended);
        }

        Task withQueues(String request, String reply) {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, request, reply, buffer, count,
                    noMoreMessages, error, ended);
        }

        Task withBuffer(RequestBuffer b) {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, b, count,
                    noMoreMessages, error, ended);
        }

        /** ADD 1 TO MQ-MSG-COUNT, no ON SIZE ERROR. */
        Task counted() {
            Money next = MESSAGE_COUNT.store(count.amount().add(BigDecimal.ONE), CobolRounding.TRUNCATION);
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, buffer, next,
                    noMoreMessages, error, ended);
        }

        Task noMore() {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, buffer, count,
                    true, error, ended);
        }

        Task end() {
            return new Task(display, requestQueueOpen, replyQueueOpen, errorQueueOpen, requestQueue, replyQueue, buffer, count,
                    noMoreMessages, error, true);
        }
    }
}
