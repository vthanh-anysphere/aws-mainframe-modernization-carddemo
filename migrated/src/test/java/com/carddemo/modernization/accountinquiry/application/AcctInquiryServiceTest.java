package com.carddemo.modernization.accountinquiry.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.accountinquiry.adapter.memory.InMemoryAcctInquiryAccounts;
import com.carddemo.modernization.accountinquiry.adapter.memory.InMemoryAcctInquiryMessaging;
import com.carddemo.modernization.accountinquiry.adapter.memory.InMemoryAcctInquiryMessaging.Operation;
import com.carddemo.modernization.shared.application.AcctDataStore;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * COACCT01 runs end to end on the in-memory transport. The completion and reason codes used here are the in-memory
 * transport's own, chosen by each test; they are not IBM MQ values (OQ-6-3). The account is record 1 of
 * app/data/ASCII/acctdata.txt:1.
 */
class AcctInquiryServiceTest {

    private static final String REQUEST_QUEUE = "CARD.DEMO.REQUEST.ACCT";
    private static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    private static final String REPLY_QUEUE = "CARD.DEMO.REPLY.ACCT";
    private static final AcctInquiryMessageIds IDS_1 = new AcctInquiryMessageIds("MSG-1", "CORREL-1");
    private static final AcctInquiryMessageIds IDS_2 = new AcctInquiryMessageIds("MSG-2", "CORREL-2");

    private static final AccountRecord ACCOUNT_1 = new AccountRecord(1L, "Y", new BigDecimal("194.00"), new BigDecimal("2020.00"),
            new BigDecimal("1020.00"), "2014-11-20", "2025-05-20", "2025-05-20", new BigDecimal("0.00"), new BigDecimal("0.00"),
            "A000000000", "          ");
    private static final String ACCOUNT_1_REPLY = "ACCOUNT ID : 00000000001ACCOUNT STATUS : YBALANCE : 00000001940{"
            + "CREDIT LIMIT : 00000020200{CASH LIMIT : 00000010200{OPEN DATE : 2014-11-20EXPR DATE : 2025-05-20"
            + "REIS DATE : 2025-05-20CREDIT BAL : 00000000000{DEBIT BAL : 00000000000{GROUP ID : " + " ".repeat(10);

    private final InMemoryAcctInquiryMessaging mq = new InMemoryAcctInquiryMessaging();
    private final InMemoryAcctInquiryAccounts accounts = new InMemoryAcctInquiryAccounts();
    private final List<String> console = new ArrayList<>();

    AcctInquiryServiceTest() {
        accounts.store(ACCOUNT_1);
    }

    private AcctInquiryRunResult run() {
        return run(accounts, AcctInquirySettings.legacy());
    }

    private AcctInquiryRunResult run(AcctDataStore store, AcctInquirySettings settings) {
        return new AcctInquiryService(mq, store, console::add, settings).run(AcctInquiryTrigger.retrieved(REQUEST_QUEUE));
    }

    private void request(AcctInquiryMessageIds ids, String payload) {
        mq.enqueue(new AcctInquiryInbound(ids, "REQUESTER.OWN.REPLY.QUEUE", payload));
    }

    private static String padded(String text) {
        return text + " ".repeat(1000 - text.length());
    }

    private static String errorLine(String step, String text, String cc, String rc, String queue) {
        return String.format("%-25s  %-25s  %s  %s  %-48s", step, text, cc, rc, queue);
    }

    private List<String> errorTexts() {
        return mq.errorRecords().stream().map(m -> m.payload().substring(0, 113)).toList();
    }

    @Test
    @DisplayName("BR-COACCT01-001 BR-COACCT01-003 BR-COACCT01-005 BR-COACCT01-016: queues open in order and the reply goes to "
            + "CARD.DEMO.REPLY.ACCT with the request's ids")
    void found_request_is_answered() {
        request(IDS_1, "INQA00000000001");

        AcctInquiryRunResult result = run();

        assertThat(result).isEqualTo(new AcctInquiryRunResult(AcctInquiryRunResult.Ending.NO_MORE_MESSAGES, 1));
        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE, "OPEN_REQUEST " + REQUEST_QUEUE, "OPEN_REPLY " + REPLY_QUEUE,
                "RECEIVE", "SEND_REPLY", "COMMIT", "RECEIVE empty", "CLOSE_REQUEST", "CLOSE_REPLY", "CLOSE_ERROR");
        assertThat(mq.deliveredReplies()).containsExactly(new AcctInquiryOutbound(padded(ACCOUNT_1_REPLY), IDS_1));
        assertThat(mq.errorRecords()).isEmpty();
        assertThat(console).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-001 BR-COACCT01-002: an unreadable trigger reports 'CICS RETREIVE' and ends before any request queue")
    void trigger_failure_ends_the_run() {
        mq.scriptNext(Operation.OPEN_ERROR, AcctInquiryMqStatus.ok(3, 4));
        request(IDS_1, "INQA00000000001");

        AcctInquiryRunResult result = new AcctInquiryService(mq, accounts, console::add, AcctInquirySettings.legacy())
                .run(AcctInquiryTrigger.notRetrieved(-27, 99));

        assertThat(result.ending()).isEqualTo(AcctInquiryRunResult.Ending.ERROR);
        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE, "SEND_ERROR", "CLOSE_ERROR");
        assertThat(errorTexts()).containsExactly(errorLine("CICS RETREIVE", "RESP: 0000002700000000END", "03", "00004", ""));
        assertThat(mq.errorRecords().get(0).ids()).isEqualTo(AcctInquiryMessageIds.NONE);
    }

    @Test
    @DisplayName("BR-COACCT01-005 BR-COACCT01-004: error queue open failure is only displayed and nothing else runs")
    void error_queue_open_failure_is_displayed() {
        mq.scriptNext(Operation.OPEN_ERROR, AcctInquiryMqStatus.failed(2, 77));

        AcctInquiryRunResult result = run();

        assertThat(result.ending()).isEqualTo(AcctInquiryRunResult.Ending.ERROR);
        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE + " failed");
        assertThat(console).containsExactly(errorLine("", "ERR MQOPEN ERR", "02", "00077", ERROR_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-005: request queue open failure writes 'INP MQOPEN ERR' and closes only the error queue")
    void request_queue_open_failure() {
        mq.scriptNext(Operation.OPEN_REQUEST, AcctInquiryMqStatus.failed(2, 85));

        run();

        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE, "OPEN_REQUEST " + REQUEST_QUEUE + " failed", "SEND_ERROR",
                "CLOSE_ERROR");
        assertThat(errorTexts()).containsExactly(errorLine("", "INP MQOPEN ERR", "02", "00085", REQUEST_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-005: reply queue open failure writes 'OUT MQOPEN ERR' and reads no request")
    void reply_queue_open_failure() {
        mq.scriptNext(Operation.OPEN_REPLY, AcctInquiryMqStatus.failed(2, 85));
        request(IDS_1, "INQA00000000001");

        run();

        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE, "OPEN_REQUEST " + REQUEST_QUEUE,
                "OPEN_REPLY " + REPLY_QUEUE + " failed", "SEND_ERROR", "CLOSE_REQUEST", "CLOSE_ERROR");
        assertThat(errorTexts()).containsExactly(errorLine("", "OUT MQOPEN ERR", "02", "00085", REPLY_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-006: each reply is committed by the SYNCPOINT before the next read")
    void commit_points() {
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "INQA00000000002");

        AcctInquiryRunResult result = run();

        assertThat(mq.events()).containsExactly("OPEN_ERROR " + ERROR_QUEUE, "OPEN_REQUEST " + REQUEST_QUEUE, "OPEN_REPLY " + REPLY_QUEUE,
                "RECEIVE", "SEND_REPLY", "COMMIT", "RECEIVE", "SEND_REPLY", "COMMIT", "RECEIVE empty", "CLOSE_REQUEST", "CLOSE_REPLY",
                "CLOSE_ERROR");
        assertThat(mq.deliveredReplies()).hasSize(2);
        assertThat(mq.pendingReplies()).isEmpty();
        assertThat(result.messageCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("BR-COACCT01-006: when the first read finds nothing no SYNCPOINT is issued")
    void empty_queue_has_no_commit() {
        AcctInquiryRunResult result = run();

        assertThat(result).isEqualTo(new AcctInquiryRunResult(AcctInquiryRunResult.Ending.NO_MORE_MESSAGES, 0));
        assertThat(mq.events()).doesNotContain("COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-007: every read waits up to 5,000 ms (configurable)")
    void wait_interval() {
        request(IDS_1, "INQA00000000001");

        run();
        new AcctInquiryService(mq, accounts, console::add, new AcctInquirySettings(REPLY_QUEUE, ERROR_QUEUE, 250, 3))
                .run(AcctInquiryTrigger.retrieved(REQUEST_QUEUE));

        assertThat(mq.waitIntervals()).containsExactly(5000, 5000, 250);
    }

    @Test
    @DisplayName("BR-COACCT01-008: a failed read writes 'INP MQGET ERR:' and ends the run with requests left")
    void read_failure_ends_the_run() {
        request(IDS_1, "INQA00000000001");
        mq.scriptNext(Operation.RECEIVE, AcctInquiryMqStatus.failed(2, 2_000_123));

        AcctInquiryRunResult result = run();

        assertThat(result).isEqualTo(new AcctInquiryRunResult(AcctInquiryRunResult.Ending.ERROR, 0));
        assertThat(mq.deliveredReplies()).isEmpty();
        assertThat(errorTexts()).containsExactly(errorLine("", "INP MQGET ERR:", "02", "00123", REQUEST_QUEUE));
        assertThat(mq.errorRecords().get(0).ids()).isEqualTo(AcctInquiryMessageIds.NONE);
        assertThat(mq.events()).endsWith("SEND_ERROR", "CLOSE_REQUEST", "CLOSE_REPLY", "CLOSE_ERROR");
    }

    @Test
    @DisplayName("BR-COACCT01-009: a short request after a reply takes bytes 5-15 from that reply")
    void short_request_reads_previous_reply() {
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "INQA");

        run();

        assertThat(mq.deliveredReplies()).extracting(AcctInquiryOutbound::payload)
                .containsExactly(padded(ACCOUNT_1_REPLY), padded("INVALID REQUEST PARAMETERS ACCT ID : UNT ID : 00FUNCTION : INQA"));
    }

    @Test
    @DisplayName("BR-COACCT01-010: invalid requests are answered and processing continues")
    void invalid_requests_are_answered() {
        request(IDS_1, "INQB00000000001");
        request(IDS_2, "INQA00000000000");
        request(IDS_1, "INQA00000000001");

        AcctInquiryRunResult result = run();

        assertThat(mq.deliveredReplies()).extracting(AcctInquiryOutbound::payload).containsExactly(
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQB"),
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000000FUNCTION : INQA"),
                padded(ACCOUNT_1_REPLY));
        assertThat(result.messageCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("BR-COACCT01-011 BR-COACCT01-012 BR-COACCT01-022: the account is read by the request's 11-digit number only")
    void lookup_uses_request_key() {
        List<Long> keys = new ArrayList<>();
        AcctDataStore recording = id -> {
            keys.add(id);
            return accounts.findAccount(id);
        };
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "INQA00000000099");

        run(recording, AcctInquirySettings.legacy());

        assertThat(keys).containsExactly(1L, 99L);
    }

    @Test
    @DisplayName("BR-COACCT01-014: not found replies with the key and writes no error record")
    void not_found_is_answered() {
        request(IDS_1, "INQA00000000099");

        run();

        assertThat(mq.deliveredReplies()).containsExactly(new AcctInquiryOutbound(
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000099"), IDS_1));
        assertThat(mq.errorRecords()).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-015: another file response sends no reply, writes the cut text with the file codes, and ends the run")
    void file_failure_ends_the_run() {
        AcctDataStore failing = id -> {
            throw new AcctInquiryFileResponseException("ACCTDAT read", 113, -1_000_042);
        };
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "INQA00000000001");

        AcctInquiryRunResult result = run(failing, AcctInquirySettings.legacy());

        assertThat(result).isEqualTo(new AcctInquiryRunResult(AcctInquiryRunResult.Ending.ERROR, 0));
        assertThat(mq.deliveredReplies()).isEmpty();
        assertThat(mq.pendingReplies()).isEmpty();
        assertThat(errorTexts()).containsExactly(errorLine("", "ERROR WHILE READING ACCTF", "13", "00042", REQUEST_QUEUE));
        assertThat(mq.errorRecords().get(0).ids()).isEqualTo(IDS_1);
        assertThat(mq.events()).containsOnlyOnce("RECEIVE");
    }

    @Test
    @DisplayName("BR-COACCT01-015: a store failure without response codes keeps the codes of the last queue operation")
    void file_failure_without_codes() {
        AcctDataStore failing = id -> {
            throw new IllegalStateException("account read failed");
        };
        mq.scriptNext(Operation.RECEIVE, AcctInquiryMqStatus.ok(5, 6));
        request(IDS_1, "INQA00000000001");

        run(failing, AcctInquirySettings.legacy());

        assertThat(errorTexts()).containsExactly(errorLine("", "ERROR WHILE READING ACCTF", "05", "00006", REQUEST_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-017: a failed reply put writes 'MQPUT ERR' with the reply queue and ends the run")
    void reply_put_failure_ends_the_run() {
        mq.scriptNext(Operation.SEND_REPLY, AcctInquiryMqStatus.failed(2, 2030));
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "INQA00000000001");

        AcctInquiryRunResult result = run();

        assertThat(result).isEqualTo(new AcctInquiryRunResult(AcctInquiryRunResult.Ending.ERROR, 0));
        assertThat(errorTexts()).containsExactly(errorLine("", "MQPUT ERR", "02", "02030", REPLY_QUEUE));
        assertThat(mq.errorRecords().get(0).ids()).isEqualTo(IDS_1);
        assertThat(mq.events()).containsOnlyOnce("RECEIVE");
    }

    @Test
    @DisplayName("BR-COACCT01-018 BR-COACCT01-016: replies and error records are 1,000 characters")
    void messages_are_1000_characters() {
        request(IDS_1, "INQA00000000001");
        mq.scriptNext(Operation.RECEIVE, AcctInquiryMqStatus.ok(0, 0));
        mq.scriptNext(Operation.RECEIVE, AcctInquiryMqStatus.failed(2, 9));

        run();

        assertThat(mq.deliveredReplies()).allSatisfy(m -> assertThat(m.payload()).hasSize(1000));
        assertThat(mq.errorRecords()).allSatisfy(m -> assertThat(m.payload()).hasSize(1000).endsWith(" ".repeat(887)));
        assertThat(mq.errorRecords()).hasSize(1);
    }

    @Test
    @DisplayName("BR-COACCT01-019 BR-COACCT01-004: a failed error put is only displayed, as 'MQPUT ERR' on CARD.DEMO.ERROR")
    void error_put_failure_is_displayed() {
        mq.scriptNext(Operation.OPEN_REQUEST, AcctInquiryMqStatus.failed(2, 85));
        mq.scriptNext(Operation.SEND_ERROR, AcctInquiryMqStatus.failed(2, 86));

        run();

        assertThat(mq.errorRecords()).isEmpty();
        assertThat(console).containsExactly(errorLine("", "MQPUT ERR", "02", "00086", ERROR_QUEUE));
        assertThat(mq.events()).endsWith("SEND_ERROR failed", "CLOSE_ERROR");
    }

    @Test
    @DisplayName("BR-COACCT01-020: request or reply close failures report nothing and restart shutdown from the first close")
    void close_failures_restart_shutdown() {
        mq.scriptNext(Operation.CLOSE_REPLY, AcctInquiryMqStatus.failed(2, 1));

        run();

        assertThat(mq.events()).endsWith("RECEIVE empty", "CLOSE_REQUEST", "CLOSE_REPLY failed", "CLOSE_REQUEST", "CLOSE_REPLY",
                "CLOSE_ERROR");
        assertThat(mq.errorRecords()).isEmpty();
        assertThat(console).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-020: an error queue close failure is written to that queue, naming it, then shutdown restarts")
    void error_queue_close_failure() {
        mq.scriptNext(Operation.CLOSE_ERROR, AcctInquiryMqStatus.failed(2, 19));

        run();

        assertThat(mq.events()).endsWith("CLOSE_REQUEST", "CLOSE_REPLY", "CLOSE_ERROR failed", "SEND_ERROR", "CLOSE_REQUEST", "CLOSE_REPLY",
                "CLOSE_ERROR");
        assertThat(errorTexts()).containsExactly(errorLine("", "MQCLOSE ERR", "02", "00019", ERROR_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-020: during shutdown a failed error-record put is displayed and shutdown restarts again")
    void shutdown_error_put_failure_is_displayed() {
        mq.scriptNext(Operation.CLOSE_REPLY, AcctInquiryMqStatus.failed(2, 1));
        mq.scriptNext(Operation.CLOSE_ERROR, AcctInquiryMqStatus.failed(2, 19));
        mq.scriptNext(Operation.SEND_ERROR, AcctInquiryMqStatus.failed(2, 20));

        run();

        assertThat(console).containsExactly(errorLine("", "MQPUT ERR", "02", "00020", ERROR_QUEUE));
    }

    @Test
    @DisplayName("BR-COACCT01-020: a close that never succeeds stops after the configured restarts (OQ-6-4-AcctInquiry)")
    void endless_close_failure_is_bounded() {
        for (int i = 0; i < 10; i++) {
            mq.scriptNext(Operation.CLOSE_REQUEST, AcctInquiryMqStatus.failed(2, 1));
        }

        assertThatThrownBy(() -> run(accounts, new AcctInquirySettings(REPLY_QUEUE, ERROR_QUEUE, 5000, 3)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("8000-TERMINATION");
        assertThat(mq.events().stream().filter(e -> e.startsWith("CLOSE_REQUEST"))).hasSize(4);
    }

    @Test
    @DisplayName("BR-COACCT01-021: the message counter counts processed requests and nothing reads it")
    void message_counter() {
        request(IDS_1, "INQA00000000001");
        request(IDS_2, "XXXX");

        assertThat(run().messageCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("BR-COACCT01-003 BR-COACCT01-004 BR-COACCT01-007: legacy settings are the program's constants")
    void legacy_settings() {
        assertThat(AcctInquirySettings.legacy()).isEqualTo(new AcctInquirySettings("CARD.DEMO.REPLY.ACCT", "CARD.DEMO.ERROR", 5000, 100));
        assertThatThrownBy(() -> new AcctInquirySettings(" ", ERROR_QUEUE, 5000, 1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("BR-COACCT01-003: the requester's reply-to queue is ignored; configured names are used")
    void configured_queue_names() {
        request(IDS_1, "INQA00000000001");

        new AcctInquiryService(mq, accounts, console::add, new AcctInquirySettings("TEST.REPLY", "TEST.ERROR", 5000, 1))
                .run(AcctInquiryTrigger.retrieved("TEST.REQUEST"));

        assertThat(mq.openedQueues()).containsExactly("TEST.ERROR", "TEST.REQUEST", "TEST.REPLY");
    }
}
