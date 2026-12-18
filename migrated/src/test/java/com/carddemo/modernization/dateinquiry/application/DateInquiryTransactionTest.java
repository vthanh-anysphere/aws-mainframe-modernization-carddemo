package com.carddemo.modernization.dateinquiry.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.dateinquiry.adapter.cics.DateInquiryStartTrigger;
import com.carddemo.modernization.dateinquiry.adapter.mq.DateInquiryInMemoryMq;
import com.carddemo.modernization.dateinquiry.adapter.mq.DateInquiryInMemoryMq.Operation;
import com.carddemo.modernization.dateinquiry.adapter.mq.DateInquiryMqEvent;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CODATE01 runs over the in-memory transport. Completion and reason codes are synthetic values chosen by the
 * test, not MQ codes: the CMQ* copybooks are not in the export (OQ-6-3).
 */
class DateInquiryTransactionTest {

    private static final String REQUEST_QUEUE = "CARD.DEMO.REQUEST.DATE";
    private static final String REPLY_QUEUE = "CARD.DEMO.REPLY.DATE";
    private static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    private static final DateInquiryQueueResult OK = DateInquiryQueueResult.ok(0, 0);
    private static final DateInquiryQueueResult NO_MESSAGE = DateInquiryQueueResult.failed(8, 77777);
    private static final DateInquiryQueueResult BROKEN = DateInquiryQueueResult.failed(-6, 123456);
    private static final DateInquiryEnvelope REQUEST_1 = new DateInquiryEnvelope("MSG-1", "CORR-1", "THEIR.REPLY.Q");
    private static final DateInquiryEnvelope REQUEST_2 = new DateInquiryEnvelope("MSG-2", "CORR-2", "OTHER.REPLY.Q");
    private static final LocalDateTime T1 = LocalDateTime.of(2026, 12, 18, 16, 22, 5);
    private static final LocalDateTime T2 = LocalDateTime.of(2026, 12, 18, 16, 22, 9);

    private final DateInquiryInMemoryMq mq = new DateInquiryInMemoryMq(OK, NO_MESSAGE);
    private final Deque<LocalDateTime> times = new ArrayDeque<>(List.of(T1, T2));
    private final List<Long> waits = new ArrayList<>();
    private final AtomicInteger triggerReads = new AtomicInteger();

    private DateInquiryRun run(DateInquiryTriggerData trigger) {
        DateInquiryTrigger counting = () -> {
            triggerReads.incrementAndGet();
            return new DateInquiryStartTrigger(trigger).retrieve();
        };
        DateInquiryQueues waitRecording = new DateInquiryQueues() {
            @Override
            public DateInquiryQueueResult openForInput(String q) {
                return mq.openForInput(q);
            }

            @Override
            public DateInquiryQueueResult openForOutput(String q) {
                return mq.openForOutput(q);
            }

            @Override
            public DateInquiryReceipt receive(String q, long waitMillis, DateInquiryEnvelope d) {
                waits.add(waitMillis);
                return mq.receive(q, waitMillis, d);
            }

            @Override
            public DateInquiryQueueResult sendReply(String q, DateInquiryEnvelope d, String p) {
                return mq.sendReply(q, d, p);
            }

            @Override
            public DateInquiryQueueResult sendError(String q, DateInquiryEnvelope d, String p) {
                return mq.sendError(q, d, p);
            }

            @Override
            public DateInquiryQueueResult close(String q) {
                return mq.close(q);
            }
        };
        return new DateInquiryTransaction(DateInquirySettings.legacy(':'), counting, waitRecording, mq, times::removeFirst, mq).run();
    }

    private DateInquiryRun runTriggered() {
        return run(DateInquiryTriggerData.normal(REQUEST_QUEUE));
    }

    private List<String> calls() {
        return mq.journal().stream().map(e -> e.operation() + (e.queue().isEmpty() ? "" : " " + e.queue()) + (e.ok() ? "" : " FAILED")).toList();
    }

    private List<DateInquiryMqEvent> puts(String queue) {
        return mq.journal().stream().filter(e -> e.operation().equals("PUT") && e.queue().equals(queue)).toList();
    }

    private static String text(String payload) {
        return payload.substring(0, 113);
    }

    @Test
    @DisplayName("BR-CODATE01-001 BR-CODATE01-003 BR-CODATE01-006 BR-CODATE01-009 BR-CODATE01-017: two requests are answered and committed one read later")
    void answersEveryRequestAndCommitsBeforeTheNextRead() {
        mq.enqueue(REQUEST_QUEUE, REQUEST_1, "ACCT00000000001");
        mq.enqueue(REQUEST_QUEUE, REQUEST_2, "anything at all, never examined");

        DateInquiryRun result = runTriggered();

        assertThat(calls()).containsExactly(
                "OPEN-OUTPUT " + ERROR_QUEUE,
                "OPEN-INPUT " + REQUEST_QUEUE,
                "OPEN-OUTPUT " + REPLY_QUEUE,
                "GET " + REQUEST_QUEUE, "PUT " + REPLY_QUEUE,
                "COMMIT",
                "GET " + REQUEST_QUEUE, "PUT " + REPLY_QUEUE,
                "COMMIT",
                "GET " + REQUEST_QUEUE + " FAILED",
                "CLOSE " + REQUEST_QUEUE, "CLOSE " + REPLY_QUEUE, "CLOSE " + ERROR_QUEUE);
        // BR-CODATE01-003: the requester's reply-to queue is ignored
        assertThat(mq.committedOn("THEIR.REPLY.Q")).isEmpty();
        assertThat(mq.committedOn(REPLY_QUEUE)).hasSize(2);
        assertThat(mq.uncommittedPuts()).isEmpty();
        assertThat(result.messageCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("BR-CODATE01-010 BR-CODATE01-011 BR-CODATE01-012 BR-CODATE01-014: each reply has its own clock value and the request's ids")
    void replyContentAndEnvelope() {
        mq.enqueue(REQUEST_QUEUE, REQUEST_1, "DATE");
        mq.enqueue(REQUEST_QUEUE, REQUEST_2, "DATE");

        runTriggered();

        List<DateInquiryInMemoryMq.Message> replies = mq.committedOn(REPLY_QUEUE);
        assertThat(replies.get(0).payload().substring(0, 46)).isEqualTo("SYSTEM DATE : 12-18-2026SYSTEM TIME : 16:22:05");
        assertThat(replies.get(1).payload().substring(0, 46)).isEqualTo("SYSTEM DATE : 12-18-2026SYSTEM TIME : 16:22:09");
        assertThat(replies).allSatisfy(m -> assertThat(m.payload()).hasSize(1000));
        assertThat(replies.get(0).envelope()).isEqualTo(REQUEST_1);
        assertThat(replies.get(1).envelope()).isEqualTo(REQUEST_2);
    }

    @Test
    @DisplayName("BR-CODATE01-006 BR-CODATE01-007: an empty first read ends the run without a SYNCPOINT; every read waits 5000 ms")
    void emptyFirstReadCommitsNothing() {
        DateInquiryRun result = runTriggered();

        assertThat(calls()).doesNotContain("COMMIT");
        assertThat(waits).containsExactly(5000L);
        assertThat(DateInquirySettings.legacy(':').waitMillis()).isEqualTo(5000);
        assertThat(result.messageCount()).isZero();
        // the no-message read does not move its codes into the error record
        assertThat(result.errorFields().field("MQ-APPL-REASON-CODE")).isEqualTo("00000");
    }

    @Test
    @DisplayName("BR-CODATE01-002: a failed trigger read is reported with the secondary code always zero, and no request is read")
    void triggerFailure() {
        DateInquiryRun result = run(DateInquiryTriggerData.failed(13, 99));

        assertThat(calls()).containsExactly("OPEN-OUTPUT " + ERROR_QUEUE, "PUT " + ERROR_QUEUE, "CLOSE " + ERROR_QUEUE);
        String error = text(puts(ERROR_QUEUE).get(0).payload());
        assertThat(error).isEqualTo(String.format("%-25s", "CICS RETRIEVE") + "  " + "RESP: 0000001300000000END"
                + "  00  00000  " + " ".repeat(48));
        assertThat(puts(ERROR_QUEUE).get(0).envelope()).isEqualTo(DateInquiryEnvelope.initial());
        assertThat(result.messageCount()).isZero();
    }

    @Test
    @DisplayName("BR-CODATE01-004 BR-CODATE01-005: an error queue that does not open is only displayed, and the trigger is not read")
    void errorQueueOpenFailure() {
        mq.failNext(Operation.OPEN_OUTPUT, ERROR_QUEUE, BROKEN);

        runTriggered();

        assertThat(calls()).containsExactly("OPEN-OUTPUT " + ERROR_QUEUE + " FAILED", "DISPLAY");
        assertThat(mq.displayed()).containsExactly(" ".repeat(27) + String.format("%-25s", "ERR MQOPEN ERR") + "  06  23456  "
                + String.format("%-48s", ERROR_QUEUE));
        assertThat(triggerReads).hasValue(0);
    }

    @Test
    @DisplayName("BR-CODATE01-005: a request queue that does not open is reported and only the error queue is closed")
    void inputQueueOpenFailure() {
        mq.failNext(Operation.OPEN_INPUT, REQUEST_QUEUE, BROKEN);

        runTriggered();

        assertThat(calls()).containsExactly("OPEN-OUTPUT " + ERROR_QUEUE, "OPEN-INPUT " + REQUEST_QUEUE + " FAILED",
                "PUT " + ERROR_QUEUE, "CLOSE " + ERROR_QUEUE);
        assertThat(text(puts(ERROR_QUEUE).get(0).payload())).isEqualTo(" ".repeat(27)
                + String.format("%-25s", "INP MQOPEN ERR") + "  06  23456  " + String.format("%-48s", REQUEST_QUEUE));
    }

    @Test
    @DisplayName("BR-CODATE01-005: a reply queue that does not open is reported and the request and error queues are closed")
    void replyQueueOpenFailure() {
        mq.failNext(Operation.OPEN_OUTPUT, REPLY_QUEUE, BROKEN);

        runTriggered();

        assertThat(calls()).containsExactly("OPEN-OUTPUT " + ERROR_QUEUE, "OPEN-INPUT " + REQUEST_QUEUE,
                "OPEN-OUTPUT " + REPLY_QUEUE + " FAILED", "PUT " + ERROR_QUEUE, "CLOSE " + REQUEST_QUEUE, "CLOSE " + ERROR_QUEUE);
        assertThat(text(puts(ERROR_QUEUE).get(0).payload())).contains("OUT MQOPEN ERR").endsWith(String.format("%-48s", REPLY_QUEUE));
    }

    @Test
    @DisplayName("BR-CODATE01-008 BR-CODATE01-015: a failed read after an answered request is reported with no-ids and the old reply-to")
    void readFailureAfterOneRequest() {
        mq.enqueue(REQUEST_QUEUE, REQUEST_1, "DATE");
        mq.enqueue(REQUEST_QUEUE, REQUEST_2, "DATE");
        DateInquiryRun result = runAfterFirstReadFails();

        DateInquiryMqEvent error = puts(ERROR_QUEUE).get(0);
        assertThat(text(error.payload())).isEqualTo(" ".repeat(27) + String.format("%-25s", "INP MQGET ERR:") + "  06  23456  "
                + String.format("%-48s", REQUEST_QUEUE));
        assertThat(error.envelope()).isEqualTo(new DateInquiryEnvelope("", "", "THEIR.REPLY.Q"));
        assertThat(mq.waitingOn(REQUEST_QUEUE)).hasSize(1);
        assertThat(result.messageCount()).isEqualTo(1);
        assertThat(calls()).endsWith("CLOSE " + REQUEST_QUEUE, "CLOSE " + REPLY_QUEUE, "CLOSE " + ERROR_QUEUE);
    }

    private DateInquiryRun runAfterFirstReadFails() {
        AtomicInteger reads = new AtomicInteger();
        DateInquiryQueues secondReadFails = new DateInquiryQueues() {
            @Override
            public DateInquiryQueueResult openForInput(String q) {
                return mq.openForInput(q);
            }

            @Override
            public DateInquiryQueueResult openForOutput(String q) {
                return mq.openForOutput(q);
            }

            @Override
            public DateInquiryReceipt receive(String q, long waitMillis, DateInquiryEnvelope d) {
                if (reads.incrementAndGet() == 2) {
                    mq.failNext(Operation.RECEIVE, q, BROKEN);
                }
                return mq.receive(q, waitMillis, d);
            }

            @Override
            public DateInquiryQueueResult sendReply(String q, DateInquiryEnvelope d, String p) {
                return mq.sendReply(q, d, p);
            }

            @Override
            public DateInquiryQueueResult sendError(String q, DateInquiryEnvelope d, String p) {
                return mq.sendError(q, d, p);
            }

            @Override
            public DateInquiryQueueResult close(String q) {
                return mq.close(q);
            }
        };
        return new DateInquiryTransaction(DateInquirySettings.legacy(':'), DateInquiryStartTrigger.forQueue(REQUEST_QUEUE),
                secondReadFails, mq, times::removeFirst, mq).run();
    }

    @Test
    @DisplayName("BR-CODATE01-013 BR-CODATE01-015: a failed reply is reported with the request's ids, uncommitted, and is not counted")
    void replyFailure() {
        mq.enqueue(REQUEST_QUEUE, REQUEST_1, "DATE");
        mq.enqueue(REQUEST_QUEUE, REQUEST_2, "DATE");
        mq.failNext(Operation.SEND_REPLY, REPLY_QUEUE, BROKEN);

        DateInquiryRun result = runTriggered();

        DateInquiryMqEvent error = puts(ERROR_QUEUE).get(0);
        assertThat(text(error.payload())).isEqualTo(" ".repeat(27) + String.format("%-25s", "MQPUT ERR") + "  06  23456  "
                + String.format("%-48s", REPLY_QUEUE));
        assertThat(error.envelope()).isEqualTo(REQUEST_1);
        assertThat(mq.waitingOn(REQUEST_QUEUE)).hasSize(1);
        assertThat(mq.uncommittedPuts()).hasSize(1);
        assertThat(mq.uncommittedGets()).hasSize(1);
        assertThat(result.messageCount()).isZero();
    }

    @Test
    @DisplayName("BR-CODATE01-015: an error record that cannot be written is displayed as 'MQPUT ERR' on the error queue")
    void errorWriteFailureIsDisplayed() {
        mq.failNext(Operation.OPEN_INPUT, REQUEST_QUEUE, BROKEN);
        mq.failNext(Operation.SEND_ERROR, ERROR_QUEUE, DateInquiryQueueResult.failed(5, 4321));

        runTriggered();

        assertThat(mq.displayed()).containsExactly(" ".repeat(27) + String.format("%-25s", "MQPUT ERR") + "  05  04321  "
                + String.format("%-48s", ERROR_QUEUE));
        assertThat(calls()).endsWith("PUT " + ERROR_QUEUE + " FAILED", "DISPLAY", "CLOSE " + ERROR_QUEUE);
    }

    @Test
    @DisplayName("BR-CODATE01-016: a failed request-queue close restarts shutdown silently")
    void requestCloseFailureRestartsShutdown() {
        mq.failNext(Operation.CLOSE, REQUEST_QUEUE, BROKEN);

        DateInquiryRun result = runTriggered();

        assertThat(calls()).endsWith("CLOSE " + REQUEST_QUEUE + " FAILED", "CLOSE " + REQUEST_QUEUE,
                "CLOSE " + REPLY_QUEUE, "CLOSE " + ERROR_QUEUE);
        assertThat(puts(ERROR_QUEUE)).isEmpty();
        assertThat(result.errorFields().field("MQ-APPL-RETURN-MESSAGE")).startsWith("MQCLOSE ERR");
    }

    @Test
    @DisplayName("BR-CODATE01-016: a failed reply-queue close records the request queue name and closes the request queue again")
    void replyCloseFailureRecordsRequestQueue() {
        mq.failNext(Operation.CLOSE, REPLY_QUEUE, BROKEN);

        DateInquiryRun result = runTriggered();

        assertThat(calls()).endsWith("CLOSE " + REQUEST_QUEUE, "CLOSE " + REPLY_QUEUE + " FAILED",
                "CLOSE " + REQUEST_QUEUE, "CLOSE " + REPLY_QUEUE, "CLOSE " + ERROR_QUEUE);
        assertThat(puts(ERROR_QUEUE)).isEmpty();
        assertThat(result.errorFields().field("MQ-APPL-QUEUE-NAME")).isEqualTo(String.format("%-48s", REQUEST_QUEUE));
    }

    @Test
    @DisplayName("BR-CODATE01-016 BR-CODATE01-004: a failed error-queue close is reported on the error queue, then shutdown restarts")
    void errorCloseFailureIsReportedOnTheErrorQueue() {
        mq.failNext(Operation.CLOSE, ERROR_QUEUE, BROKEN);

        runTriggered();

        assertThat(calls()).endsWith("CLOSE " + ERROR_QUEUE + " FAILED", "PUT " + ERROR_QUEUE,
                "CLOSE " + REQUEST_QUEUE, "CLOSE " + REPLY_QUEUE, "CLOSE " + ERROR_QUEUE);
        assertThat(text(puts(ERROR_QUEUE).get(0).payload())).contains("MQCLOSE ERR").endsWith(String.format("%-48s", ERROR_QUEUE));
    }

    @Test
    @DisplayName("BR-CODATE01-003 BR-CODATE01-004 BR-CODATE01-007: legacy configuration values")
    void legacySettings() {
        DateInquirySettings s = DateInquirySettings.legacy(':');
        assertThat(s.replyQueue()).isEqualTo("CARD.DEMO.REPLY.DATE");
        assertThat(s.errorQueue()).isEqualTo("CARD.DEMO.ERROR");
        assertThat(s.waitMillis()).isEqualTo(5000);
    }
}
