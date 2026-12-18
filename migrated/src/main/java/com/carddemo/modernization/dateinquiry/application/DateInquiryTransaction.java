package com.carddemo.modernization.dateinquiry.application;

import com.carddemo.modernization.dateinquiry.domain.DateInquiryErrorRecord;
import com.carddemo.modernization.dateinquiry.domain.DateInquiryReplyText;
import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * CODATE01, the MQ-triggered date/time inquiry (transaction CDRD), as a use case. One {@link #run()} is one
 * triggered task: open the error queue, read the trigger, open the request and reply queues, answer requests until
 * a read waits in vain, then close the queues. The paragraph order of 1000-CONTROL (CODATE01.cbl:127-169) is kept,
 * and every PERFORM 8000-TERMINATION ends the run, as its EXEC CICS RETURN does.
 */
public final class DateInquiryTransaction {

    private final DateInquirySettings settings;
    private final DateInquiryTrigger trigger;
    private final DateInquiryQueues queues;
    private final DateInquiryUnitOfWork unitOfWork;
    private final DateInquiryClock clock;
    private final DateInquiryConsole console;

    public DateInquiryTransaction(DateInquirySettings settings, DateInquiryTrigger trigger, DateInquiryQueues queues,
            DateInquiryUnitOfWork unitOfWork, DateInquiryClock clock, DateInquiryConsole console) {
        this.settings = settings;
        this.trigger = trigger;
        this.queues = queues;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
        this.console = console;
    }

    /**
     * 1000-CONTROL and 4000-MAIN-PROCESS: one request is answered, then each further read is preceded by a
     * SYNCPOINT that commits the previous request and its reply. A first read that finds nothing commits nothing.
     */
    @BusinessRule({"BR-CODATE01-001", "BR-CODATE01-006"})
    public DateInquiryRun run() {
        DateInquiryRunState s = openErrorQueue(DateInquiryRunState.start());
        if (!s.ended()) {
            s = retrieveTrigger(s);
        }
        if (!s.ended()) {
            s = openInputQueue(s);
        }
        if (!s.ended()) {
            s = openOutputQueue(s);
        }
        if (!s.ended()) {
            s = getRequest(s);
        }
        while (!s.ended() && !s.noMoreMessages()) {
            unitOfWork.commit();
            s = getRequest(s);
        }
        if (!s.ended()) {
            s = terminate(s);
        }
        return new DateInquiryRun(s.count().asLong(), s.errorFields());
    }

    /** 2100-OPEN-ERROR-QUEUE (CODATE01.cbl:238-271): a failure is only displayed, then the run ends. */
    @BusinessRule({"BR-CODATE01-004", "BR-CODATE01-005"})
    private DateInquiryRunState openErrorQueue(DateInquiryRunState s) {
        DateInquiryQueueResult r = queues.openForOutput(settings.errorQueue());
        if (r.ok()) {
            return s.withCodes(r).withOpen(s.inputOpen(), s.replyOpen(), true);
        }
        DateInquiryRunState failed = s.failed(r, settings.errorQueue(), DateInquiryErrorRecord.ERROR_QUEUE_OPEN_FAILED);
        console.show(failed.errorFields().text());
        return terminate(failed);
    }

    /** EXEC CICS RETRIEVE (CODATE01.cbl:140-159): the request queue comes from the trigger message. */
    @BusinessRule({"BR-CODATE01-001", "BR-CODATE01-002", "BR-CODATE01-003"})
    private DateInquiryRunState retrieveTrigger(DateInquiryRunState s) {
        DateInquiryTriggerData data = trigger.retrieve();
        if (data.normal()) {
            return s.withQueues(data.queueName().stripTrailing(), settings.replyQueue());
        }
        return reportAndEnd(s.withErrorFields(s.errorFields().triggerFailed(data.response(), data.response2())));
    }

    /** 2300-OPEN-INPUT-QUEUE (CODATE01.cbl:171-202). */
    @BusinessRule("BR-CODATE01-005")
    private DateInquiryRunState openInputQueue(DateInquiryRunState s) {
        DateInquiryQueueResult r = queues.openForInput(s.inputQueue());
        if (r.ok()) {
            return s.withCodes(r).withOpen(true, s.replyOpen(), s.errorOpen());
        }
        return reportAndEnd(s.failed(r, s.inputQueue(), DateInquiryErrorRecord.INPUT_QUEUE_OPEN_FAILED));
    }

    /** 2400-OPEN-OUTPUT-QUEUE (CODATE01.cbl:204-236): always the configured reply queue. */
    @BusinessRule({"BR-CODATE01-003", "BR-CODATE01-005"})
    private DateInquiryRunState openOutputQueue(DateInquiryRunState s) {
        DateInquiryQueueResult r = queues.openForOutput(s.replyQueue());
        if (r.ok()) {
            return s.withCodes(r).withOpen(s.inputOpen(), true, s.errorOpen());
        }
        return reportAndEnd(s.failed(r, s.replyQueue(), DateInquiryErrorRecord.REPLY_QUEUE_OPEN_FAILED));
    }

    /**
     * 3000-GET-REQUEST (CODATE01.cbl:283-337). The no-message reason is tested only after a not-OK completion; any
     * other not-OK read is reported and ends the run.
     */
    @BusinessRule({"BR-CODATE01-007", "BR-CODATE01-008", "BR-CODATE01-017"})
    private DateInquiryRunState getRequest(DateInquiryRunState from) {
        DateInquiryRunState s = from.withDescriptor(from.descriptor().withNoIds());
        DateInquiryReceipt receipt = queues.receive(s.inputQueue(), settings.waitMillis(), s.descriptor());
        s = s.withDescriptor(receipt.envelope());
        if (receipt.result().ok()) {
            DateInquiryRunState answered = processRequestReply(s.withCodes(receipt.result()));
            return answered.ended() ? answered : answered.counted();
        }
        if (receipt.noMessageAvailable()) {
            return s.withNoMoreMessages();
        }
        return reportAndEnd(s.failed(receipt.result(), s.inputQueue(), DateInquiryErrorRecord.REQUEST_READ_FAILED));
    }

    /**
     * 4000-PROCESS-REQUEST-REPLY and 4100-PUT-REPLY (CODATE01.cbl:339-403): whatever the request contains, the
     * clock is read for this request and the date/time reply is put on the fixed reply queue with the request's
     * message and correlation ids. The requester's reply-to queue is not used.
     */
    @BusinessRule({"BR-CODATE01-003", "BR-CODATE01-009", "BR-CODATE01-010", "BR-CODATE01-011", "BR-CODATE01-012",
            "BR-CODATE01-013", "BR-CODATE01-014"})
    private DateInquiryRunState processRequestReply(DateInquiryRunState s) {
        String reply = DateInquiryReplyText.compose(clock.askTime(), settings.timeSeparator());
        DateInquiryQueueResult r = queues.sendReply(s.replyQueue(), s.descriptor(), reply);
        if (r.ok()) {
            return s.withCodes(r);
        }
        return reportAndEnd(s.failed(r, s.replyQueue(), DateInquiryErrorRecord.PUT_FAILED));
    }

    private DateInquiryRunState reportAndEnd(DateInquiryRunState s) {
        return terminate(sendError(s));
    }

    /**
     * 9000-ERROR (CODATE01.cbl:405-441): the error record goes to the error queue with whatever ids the descriptor
     * holds. If that put fails, the record (now 'MQPUT ERR' and the error queue name) is only displayed.
     */
    @BusinessRule({"BR-CODATE01-004", "BR-CODATE01-015"})
    private DateInquiryRunState sendError(DateInquiryRunState s) {
        DateInquiryQueueResult r = queues.sendError(settings.errorQueue(), s.descriptor(), s.errorFields().payload());
        if (r.ok()) {
            return s.withCodes(r);
        }
        DateInquiryRunState failed = s.failed(r, settings.errorQueue(), DateInquiryErrorRecord.PUT_FAILED);
        console.show(failed.errorFields().text());
        return failed;
    }

    /**
     * 8000-TERMINATION (CODATE01.cbl:442-454) with 5000/5100/5200: close each queue whose open flag is set, in the
     * order request, reply, error. The flags are never cleared, and a failed close performs 8000-TERMINATION again,
     * so shutdown restarts from the first queue (suspected defect, reproduced; it repeats for as long as a close
     * fails). A failed request or reply close is not reported, and the reply close records the request queue name
     * (CODATE01.cbl:496); a failed error-queue close is reported on the error queue.
     */
    @BusinessRule("BR-CODATE01-016")
    private DateInquiryRunState terminate(DateInquiryRunState from) {
        DateInquiryRunState s = from;
        boolean restart = true;
        while (restart) {
            restart = false;
            if (s.inputOpen()) {
                DateInquiryQueueResult r = queues.close(s.inputQueue());
                if (!r.ok()) {
                    s = s.failed(r, s.inputQueue(), DateInquiryErrorRecord.CLOSE_FAILED);
                    restart = true;
                    continue;
                }
                s = s.withCodes(r);
            }
            if (s.replyOpen()) {
                DateInquiryQueueResult r = queues.close(s.replyQueue());
                if (!r.ok()) {
                    s = s.failed(r, s.inputQueue(), DateInquiryErrorRecord.CLOSE_FAILED);
                    restart = true;
                    continue;
                }
                s = s.withCodes(r);
            }
            if (s.errorOpen()) {
                DateInquiryQueueResult r = queues.close(settings.errorQueue());
                if (!r.ok()) {
                    s = sendError(s.failed(r, settings.errorQueue(), DateInquiryErrorRecord.CLOSE_FAILED));
                    restart = true;
                    continue;
                }
                s = s.withCodes(r);
            }
        }
        return s.withEnded();
    }
}
