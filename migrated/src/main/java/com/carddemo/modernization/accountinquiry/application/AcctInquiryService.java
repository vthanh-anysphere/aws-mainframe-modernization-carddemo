package com.carddemo.modernization.accountinquiry.application;

import com.carddemo.modernization.accountinquiry.domain.AcctInquiryErrorRecord;
import com.carddemo.modernization.accountinquiry.domain.AcctInquiryReceiveBuffer;
import com.carddemo.modernization.accountinquiry.domain.AcctInquiryReply;
import com.carddemo.modernization.accountinquiry.domain.AcctInquiryRequest;
import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.PicNumber;
import com.carddemo.modernization.shared.application.AcctDataStore;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * COACCT01 (transaction CDRA): one MQ-triggered run that answers account inquiries from ACCTDAT until the request
 * queue stays empty for the wait interval. The paragraphs keep their legacy order; the program's WORKING-STORAGE
 * (error display, receive buffer, descriptor ids, open flags, counter) flows through the run as one {@link Run} value,
 * fresh for every run because the program is IS INITIAL.
 */
public final class AcctInquiryService {

    private static final PicNumber MSG_COUNT = PicNumber.of("9(09)");

    private final AcctInquiryMessaging messaging;
    private final AcctDataStore accounts;
    private final AcctInquiryConsole console;
    private final AcctInquirySettings settings;

    public AcctInquiryService(AcctInquiryMessaging messaging, AcctDataStore accounts, AcctInquiryConsole console, AcctInquirySettings settings) {
        this.messaging = messaging;
        this.accounts = accounts;
        this.console = console;
        this.settings = settings;
    }

    /** 1000-CONTROL (COACCT01.cbl:178-219). */
    @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-005", "BR-COACCT01-006"})
    public AcctInquiryRunResult run(AcctInquiryTrigger trigger) {
        Run run = openErrorQueue(Run.initial());
        if (run.ended()) {
            return run.result();
        }
        run = retrieveTrigger(run, trigger);
        if (run.ended()) {
            return run.result();
        }
        run = openRequestQueue(run);
        if (run.ended()) {
            return run.result();
        }
        run = openReplyQueue(run);
        if (run.ended()) {
            return run.result();
        }
        run = getRequest(run);
        while (!run.ended() && !run.noMoreMessages()) {
            messaging.commit();
            run = getRequest(run);
        }
        return run.ended() ? run.result() : terminate(run).result();
    }

    /** 2100-OPEN-ERROR-QUEUE: opened first; if it fails the record is only displayed (COACCT01.cbl:289-322). */
    @BusinessRule({"BR-COACCT01-004", "BR-COACCT01-005"})
    private Run openErrorQueue(Run run) {
        String name = settings.errorQueueName();
        AcctInquiryMqStatus status = messaging.openErrorQueue(name);
        Run after = run.withCodes(status);
        if (status.completedOk()) {
            return after.withErrorQueueOpen();
        }
        Run failed = after.withError(after.error().withQueueName(name).withText(AcctInquiryErrorRecord.ERROR_QUEUE_OPEN_FAILED));
        console.record(failed.error().text());
        return terminate(failed);
    }

    /** RETRIEVE INTO(MQTM): the request queue comes from the trigger; the reply queue is set only on success. */
    @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-002", "BR-COACCT01-003"})
    private Run retrieveTrigger(Run run, AcctInquiryTrigger trigger) {
        if (trigger.requestQueueName().isPresent()) {
            return run.withQueues(trigger.requestQueueName().get(), settings.replyQueueName());
        }
        return fail(run.withError(run.error().withTriggerFailure(trigger.resp())));
    }

    /** 2300-OPEN-INPUT-QUEUE (COACCT01.cbl:222-253). */
    @BusinessRule("BR-COACCT01-005")
    private Run openRequestQueue(Run run) {
        AcctInquiryMqStatus status = messaging.openRequestQueue(run.requestQueue());
        Run after = run.withCodes(status);
        if (status.completedOk()) {
            return after.withRequestQueueOpen();
        }
        return fail(after.withError(after.error().withQueueName(run.requestQueue()).withText(AcctInquiryErrorRecord.REQUEST_QUEUE_OPEN_FAILED)));
    }

    /** 2400-OPEN-OUTPUT-QUEUE (COACCT01.cbl:255-287). */
    @BusinessRule({"BR-COACCT01-003", "BR-COACCT01-005"})
    private Run openReplyQueue(Run run) {
        AcctInquiryMqStatus status = messaging.openReplyQueue(run.replyQueue());
        Run after = run.withCodes(status);
        if (status.completedOk()) {
            return after.withReplyQueueOpen();
        }
        return fail(after.withError(after.error().withQueueName(run.replyQueue()).withText(AcctInquiryErrorRecord.REPLY_QUEUE_OPEN_FAILED)));
    }

    /**
     * 3000-GET-REQUEST (COACCT01.cbl:333-387): the descriptor ids are reset to none, the read waits up to the wait
     * interval, and a successful read lays the data over the 1,000-byte buffer and copies the whole buffer to the
     * request. The reply-to queue is saved but never used.
     */
    @BusinessRule({"BR-COACCT01-007", "BR-COACCT01-008", "BR-COACCT01-009", "BR-COACCT01-021"})
    private Run getRequest(Run run) {
        Run before = run.withIds(AcctInquiryMessageIds.NONE);
        AcctInquiryReceipt receipt = messaging.receiveRequest(settings.waitIntervalMillis());
        if (receipt.status().completedOk()) {
            AcctInquiryInbound inbound = receipt.message().orElseThrow();
            Run received = before.withCodes(receipt.status()).withIds(inbound.ids()).withBuffer(before.buffer().receive(inbound.payload()));
            Run processed = processRequestReply(received, inbound.ids());
            return processed.ended() ? processed : processed.counted();
        }
        if (receipt.noMessageAvailable()) {
            return before.withNoMoreMessages();
        }
        Run failed = before.withCodes(receipt.status());
        return fail(failed.withError(failed.error().withQueueName(run.requestQueue()).withText(AcctInquiryErrorRecord.REQUEST_READ_FAILED)));
    }

    /** 4000-PROCESS-REQUEST-REPLY (COACCT01.cbl:390-460). */
    @BusinessRule({"BR-COACCT01-010", "BR-COACCT01-011", "BR-COACCT01-012", "BR-COACCT01-014", "BR-COACCT01-015", "BR-COACCT01-022"})
    private Run processRequestReply(Run run, AcctInquiryMessageIds saved) {
        AcctInquiryRequest request = AcctInquiryRequest.from(run.buffer());
        if (!request.isAccountLookup()) {
            return putReply(run, AcctInquiryReply.invalidRequest(request), saved);
        }
        Optional<AccountRecord> account;
        try {
            account = accounts.findAccount(request.accountNumber());
        } catch (IllegalStateException failure) {
            return fail(fileReadFailed(run, failure));
        }
        return account.map(found -> putReply(run, AcctInquiryReply.found(found), saved))
                .orElseGet(() -> putReply(run, AcctInquiryReply.notFound(request), saved));
    }

    /**
     * WHEN OTHER of the ACCTDAT read: RESP and RESP2 go into the code fields. A store that reports no codes leaves the
     * fields as the last queue operation set them (OQ-6-3-AcctInquiry).
     */
    @BusinessRule("BR-COACCT01-015")
    private static Run fileReadFailed(Run run, IllegalStateException failure) {
        AcctInquiryErrorRecord error = run.error();
        if (failure instanceof AcctInquiryFileResponseException codes) {
            error = error.withCodes(codes.resp(), codes.resp2());
        }
        return run.withError(error.withFileReadFailure(run.requestQueue()));
    }

    /** 4100-PUT-REPLY (COACCT01.cbl:462-499): the request's ids go on the reply; a failed put ends the run. */
    @BusinessRule({"BR-COACCT01-003", "BR-COACCT01-016", "BR-COACCT01-017", "BR-COACCT01-018"})
    private Run putReply(Run run, AcctInquiryReply reply, AcctInquiryMessageIds saved) {
        Run held = run.withBuffer(run.buffer().hold(reply.text())).withIds(saved);
        AcctInquiryMqStatus status = messaging.sendReply(new AcctInquiryOutbound(held.buffer().content(), saved));
        Run after = held.withCodes(status);
        if (status.completedOk()) {
            return after;
        }
        return fail(after.withError(after.error().withQueueName(run.replyQueue()).withText(AcctInquiryErrorRecord.PUT_FAILED)));
    }

    /** PERFORM 9000-ERROR then PERFORM 8000-TERMINATION, the pair every error path ends with. */
    private Run fail(Run run) {
        return terminate(reportError(run));
    }

    /**
     * 9000-ERROR (COACCT01.cbl:501-537): the record goes to the error queue with whatever ids the descriptor holds.
     * If that put fails, the record (now 'MQPUT ERR' with the error queue name) is only displayed.
     */
    @BusinessRule({"BR-COACCT01-004", "BR-COACCT01-019"})
    private Run reportError(Run run) {
        Run held = run.withBuffer(run.buffer().hold(run.error().message()));
        AcctInquiryMqStatus status = messaging.sendError(new AcctInquiryOutbound(held.buffer().content(), held.ids()));
        Run after = held.withCodes(status);
        if (status.completedOk()) {
            return after;
        }
        Run failed = after.withError(after.error().withQueueName(settings.errorQueueName()).withText(AcctInquiryErrorRecord.PUT_FAILED));
        console.record(failed.error().text());
        return failed;
    }

    /**
     * 8000-TERMINATION (COACCT01.cbl:538-619). A close failure performs 8000-TERMINATION again, whose EXEC CICS RETURN
     * ends the task, so shutdown restarts from the first close while the open flags stay set.
     */
    @BusinessRule({"BR-COACCT01-006", "BR-COACCT01-020"})
    private Run terminate(Run run) {
        Run current = run;
        for (int restarts = 0; restarts <= settings.terminationRestartLimit(); restarts++) {
            Optional<Run> restart = closePass(current);
            if (restart.isEmpty()) {
                return current.withEnded();
            }
            current = restart.get();
        }
        throw new IllegalStateException("8000-TERMINATION restarted more than " + settings.terminationRestartLimit()
                + " times; the legacy recursion has no limit (OQ-6-4-AcctInquiry)");
    }

    /** One pass of the three closes; returns the state to restart with, or empty when every close succeeded. */
    @BusinessRule("BR-COACCT01-020")
    private Optional<Run> closePass(Run run) {
        Run current = run;
        if (current.requestQueueOpen()) {
            AcctInquiryMqStatus status = messaging.closeRequestQueue();
            current = current.withCodes(status);
            if (!status.completedOk()) {
                return Optional.of(current.withError(current.error().withQueueName(current.requestQueue()).withText(AcctInquiryErrorRecord.CLOSE_FAILED)));
            }
        }
        if (current.replyQueueOpen()) {
            AcctInquiryMqStatus status = messaging.closeReplyQueue();
            current = current.withCodes(status);
            if (!status.completedOk()) {
                return Optional.of(current.withError(current.error().withQueueName(current.requestQueue()).withText(AcctInquiryErrorRecord.CLOSE_FAILED)));
            }
        }
        if (current.errorQueueOpen()) {
            AcctInquiryMqStatus status = messaging.closeErrorQueue();
            current = current.withCodes(status);
            if (!status.completedOk()) {
                Run failed = current.withError(current.error().withQueueName(settings.errorQueueName()).withText(AcctInquiryErrorRecord.CLOSE_FAILED));
                return Optional.of(reportError(failed));
            }
        }
        return Optional.empty();
    }

    /**
     * The WORKING-STORAGE of one run. {@code requestQueueOpen} is the legacy REPLY-QUEUE-OPEN flag and
     * {@code replyQueueOpen} the RESP-QUEUE-OPEN flag (their names are crossed in the source, COACCT01.cbl:245,279).
     */
    private record Run(AcctInquiryErrorRecord error, AcctInquiryReceiveBuffer buffer, AcctInquiryMessageIds ids, String requestQueue,
            String replyQueue, boolean errorQueueOpen, boolean requestQueueOpen, boolean replyQueueOpen, long messageCount,
            boolean noMoreMessages, boolean ended) {

        /** MOVE SPACES TO INPUT-QUEUE-NAME ... and INITIALIZE MQ-ERR-DISPLAY (COACCT01.cbl:180-185). */
        static Run initial() {
            return new Run(AcctInquiryErrorRecord.initial(), AcctInquiryReceiveBuffer.initial(), AcctInquiryMessageIds.NONE, "", "",
                    false, false, false, 0, false, false);
        }

        Run withCodes(AcctInquiryMqStatus status) {
            return withError(error.withCodes(status.conditionCode(), status.reasonCode()));
        }

        Run withError(AcctInquiryErrorRecord value) {
            return new Run(value, buffer, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withBuffer(AcctInquiryReceiveBuffer value) {
            return new Run(error, value, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withIds(AcctInquiryMessageIds value) {
            return new Run(error, buffer, value, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withQueues(String request, String reply) {
            return new Run(error, buffer, ids, request, reply, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withErrorQueueOpen() {
            return new Run(error, buffer, ids, requestQueue, replyQueue, true, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withRequestQueueOpen() {
            return new Run(error, buffer, ids, requestQueue, replyQueue, errorQueueOpen, true, replyQueueOpen, messageCount,
                    noMoreMessages, ended);
        }

        Run withReplyQueueOpen() {
            return new Run(error, buffer, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, true, messageCount,
                    noMoreMessages, ended);
        }

        /** ADD 1 TO MQ-MSG-COUNT, PIC 9(09) without ON SIZE ERROR (COACCT01.cbl:375). */
        Run counted() {
            long next = MSG_COUNT.store(BigDecimal.valueOf(messageCount).add(BigDecimal.ONE), CobolRounding.TRUNCATION).amount().longValueExact();
            return new Run(error, buffer, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, next,
                    noMoreMessages, ended);
        }

        Run withNoMoreMessages() {
            return new Run(error, buffer, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    true, ended);
        }

        Run withEnded() {
            return new Run(error, buffer, ids, requestQueue, replyQueue, errorQueueOpen, requestQueueOpen, replyQueueOpen, messageCount,
                    noMoreMessages, true);
        }

        AcctInquiryRunResult result() {
            return new AcctInquiryRunResult(noMoreMessages ? AcctInquiryRunResult.Ending.NO_MORE_MESSAGES : AcctInquiryRunResult.Ending.ERROR,
                    messageCount);
        }
    }
}
