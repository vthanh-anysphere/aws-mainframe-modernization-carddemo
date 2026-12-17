package com.example.modernization.poc.mq;

import static com.example.modernization.poc.mq.MqTestSupport.ERROR_QUEUE;
import static com.example.modernization.poc.mq.MqTestSupport.errorRecord;
import static com.example.modernization.poc.mq.MqTestSupport.padded;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.shared.account.AccountRepository;
import com.example.modernization.support.TestDatabase;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class Coacct01ServiceTest {
    private static final String INPUT = "CARD.DEMO.REQUEST.ACCT";
    private static final String REPLY = "CARD.DEMO.REPLY.ACCT";
    private static final String CLIENT_REPLY_TO = "CLIENT.REPLY.Q";

    /** Record 1 of app/data/ASCII/acctdata.txt; the amounts are the record's own zoned bytes. */
    private static final String ACCOUNT_1_REPLY = "ACCOUNT ID : 00000000001"
            + "ACCOUNT STATUS : Y"
            + "BALANCE : 00000001940{"
            + "CREDIT LIMIT : 00000020200{"
            + "CASH LIMIT : 00000010200{"
            + "OPEN DATE : 2014-11-20"
            + "EXPR DATE : 2025-05-20"
            + "REIS DATE : 2025-05-20"
            + "CREDIT BAL : 00000000000{"
            + "DEBIT BAL : 00000000000{"
            + "GROUP ID :           ";

    private JdbcTemplate jdbc;
    private InMemoryMessageQueue mq;
    private Coacct01Service service;
    private int sent;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(TestDatabase.fresh());
        insertAccount(1, "Y", "194.00", "2020.00", "1020.00", "2014-11-20", "2025-05-20", "2025-05-20",
                "0.00", "0.00", "A000000000", "");
        mq = new InMemoryMessageQueue();
        service = service(MqSettings.legacy());
    }

    private Coacct01Service service(MqSettings settings) {
        return new Coacct01Service(mq, new AccountRepository(jdbc), QueueNames.legacy(), settings);
    }

    private void insertAccount(long id, String status, String bal, String credit, String cash, String open,
            String expiry, String reissue, String cycCredit, String cycDebit, String zip, String group) {
        jdbc.update("INSERT INTO account VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", id, status, new BigDecimal(bal),
                new BigDecimal(credit), new BigDecimal(cash), open, expiry, reissue, new BigDecimal(cycCredit),
                new BigDecimal(cycDebit), zip, group);
    }

    private void request(String payload) {
        sent++;
        mq.send(INPUT, MqMessage.text(payload, "MSG-" + sent, "CORR-" + sent, CLIENT_REPLY_TO));
    }

    private RunResult run() {
        return service.run(CicsRetrieve.normal(INPUT));
    }

    private List<String> replies() {
        return mq.messages(REPLY).stream().map(MqMessage::payload).toList();
    }

    private List<String> errors() {
        return mq.messages(ERROR_QUEUE).stream().map(MqMessage::payload).toList();
    }

    @Test
    @DisplayName("BR-COACCT01-004 found account: 252-character labelled reply, no separators, padded to 1000")
    void br004_replyLayout() {
        request("INQA00000000001");
        RunResult r = run();
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
        assertThat(ACCOUNT_1_REPLY).hasSize(252);
        assertThat(replies()).containsExactly(padded(ACCOUNT_1_REPLY));
        assertThat(replies().get(0)).hasSize(1000).doesNotContain("A000000000");
    }

    @Test
    @DisplayName("BR-COACCT01-004 field offsets of the reply follow WS-ACCT-RESPONSE")
    void br004_offsets() {
        insertAccount(12345678901L, "N", "1.23", "2.34", "3.45", "2020-01-31", "2029-12-31", "2024-06-30",
                "4.56", "5.67", "99999", "GRP01");
        request("INQA12345678901");
        run();
        String reply = replies().get(0);
        assertThat(reply.substring(13, 24)).isEqualTo("12345678901");
        assertThat(reply.substring(41, 42)).isEqualTo("N");
        assertThat(reply.substring(52, 64)).isEqualTo("00000000012C");
        assertThat(reply.substring(79, 91)).isEqualTo("00000000023D");
        assertThat(reply.substring(104, 116)).isEqualTo("00000000034E");
        assertThat(reply.substring(128, 138)).isEqualTo("2020-01-31");
        assertThat(reply.substring(150, 160)).isEqualTo("2029-12-31");
        assertThat(reply.substring(172, 182)).isEqualTo("2024-06-30");
        assertThat(reply.substring(195, 207)).isEqualTo("00000000045F");
        assertThat(reply.substring(219, 231)).isEqualTo("00000000056G");
        assertThat(reply.substring(242, 252)).isEqualTo("GRP01     ");
        assertThat(reply.substring(252)).isBlank();
    }

    @Test
    @DisplayName("BR-COACCT01-005 amounts are 12 zoned digits with the sign overpunched, negative and positive")
    void br005_overpunch() {
        insertAccount(2, "Y", "-1234.56", "1000.00", "5000.01", "2020-01-01", "2030-01-01", "2030-01-01",
                "0.00", "-0.01", "12345", "G");
        request("INQA00000000002");
        run();
        String reply = replies().get(0);
        assertThat(reply).contains("BALANCE : 00000012345O");
        assertThat(reply).contains("CREDIT LIMIT : 00000010000{");
        assertThat(reply).contains("CASH LIMIT : 00000050000A");
        assertThat(reply).contains("CREDIT BAL : 00000000000{");
        assertThat(reply).contains("DEBIT BAL : 00000000000J");
    }

    @Test
    @DisplayName("BR-COACCT01-006 account not found: reply with the 11 key characters, next message still processed")
    void br006_notFound() {
        request("INQA00000000099");
        request("INQA00000000001");
        RunResult r = run();
        assertThat(replies()).containsExactly(
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000099"),
                padded(ACCOUNT_1_REPLY));
        assertThat(errors()).isEmpty();
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-COACCT01-002 other function or zero key: reply names key and function, no space before FUNCTION")
    void br002_invalidRequest() {
        request("INQX00000000001");
        request("INQA00000000000");
        request("inqa00000000001");
        run();
        assertThat(replies()).containsExactly(
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQX"),
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000000FUNCTION : INQA"),
                padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : inqa"));
    }

    @Test
    @DisplayName("BR-COACCT01-001 a short request keeps the tail of the previous reply in the key positions")
    void br001_staleBuffer() {
        insertAccount(10, "Y", "10.00", "10.00", "10.00", "2020-01-01", "2030-01-01", "2030-01-01",
                "0.00", "0.00", "1", "TEN");
        request("INQA00000000001");
        // 14 characters: the 11th key digit comes from position 15 of the previous reply ('0').
        request("INQA0000000001");
        run();
        assertThat(replies()).hasSize(2);
        assertThat(replies().get(1)).startsWith("ACCOUNT ID : 00000000010ACCOUNT STATUS : Y");
    }

    @Test
    @DisplayName("BR-COACCT01-001 only the first 1000 characters of the receive area are the request")
    void br001_fixedLayout() {
        request("INQA00000000001" + "X".repeat(985));
        run();
        assertThat(replies()).containsExactly(padded(ACCOUNT_1_REPLY));
    }

    @Test
    @DisplayName("BR-COACCT01-007 account file error: truncated text and codes on the error queue, no reply, program ends")
    void br007_fileError() {
        service = service(new MqSettings(5000, ":", 100, 13, 123456));
        jdbc.execute("DROP TABLE account");
        request("INQA00000000001");
        request("INQA00000000002");
        RunResult r = run();
        assertThat(errors()).containsExactly(
                errorRecord("", "ERROR WHILE READING ACCTF", "13", "23456", INPUT));
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).extracting(MqMessage::payload).containsExactly("INQA00000000002");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-COACCT01-012 get failure: 'INP MQGET ERR:' with low-order code digits and the input queue, then end")
    void br012_getFailure() {
        mq.failNext(InMemoryMessageQueue.Op.GET, INPUT, MqStatus.failed(123, 987654));
        request("INQA00000000001");
        RunResult r = run();
        assertThat(errors()).containsExactly(errorRecord("", "INP MQGET ERR:", "23", "87654", INPUT));
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).hasSize(1);
        assertThat(mq.journal()).endsWith("CLOSE " + INPUT + " -> OK", "CLOSE " + REPLY + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK", "COMMIT");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-COACCT01-017 reply put failure: 'MQPUT ERR' with the reply queue on the error queue, program ends")
    void br017_putFailure() {
        mq.failNext(InMemoryMessageQueue.Op.PUT, REPLY, MqStatus.failed(9, 5307));
        request("INQA00000000001");
        request("INQA00000000001");
        RunResult r = run();
        assertThat(errors()).containsExactly(errorRecord("", "MQPUT ERR", "09", "05307", REPLY));
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).hasSize(1);
        // The error put reuses the descriptor of the failed reply (BR-COACCT01-016 open question).
        assertThat(mq.messages(ERROR_QUEUE).get(0).correlationId()).isEqualTo("CORR-1");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-COACCT01-009 replies go to CARD.DEMO.REPLY.ACCT, never to the request's reply-to queue")
    void br009_fixedReplyQueue() {
        request("INQA00000000001");
        run();
        assertThat(mq.messages(CLIENT_REPLY_TO)).isEmpty();
        assertThat(mq.messages(REPLY)).hasSize(1);
        assertThat(mq.messages(REPLY).get(0).replyToQueue()).isEqualTo(CLIENT_REPLY_TO);
    }

    @Test
    @DisplayName("BR-COACCT01-010 reply keeps the request's message id and correlation id, string format, 1000 characters")
    void br010_replyIdentity() {
        request("INQA00000000001");
        run();
        MqMessage reply = mq.messages(REPLY).get(0);
        assertThat(reply.messageId()).isEqualTo("MSG-1");
        assertThat(reply.correlationId()).isEqualTo("CORR-1");
        assertThat(reply.format()).isEqualTo(MqMessage.FORMAT_STRING);
        assertThat(reply.payload()).hasSize(1000);
    }

    @Test
    @DisplayName("BR-COACCT01-011 each get waits 5000 ms; the first empty wait ends the program normally")
    void br011_polling() {
        RunResult r = run();
        assertThat(mq.requestedWaits()).containsExactly(5000L);
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
        assertThat(mq.journal()).containsExactly(
                "OPEN " + ERROR_QUEUE + " OUTPUT -> OK",
                "OPEN " + INPUT + " INPUT_SHARED -> OK",
                "OPEN " + REPLY + " OUTPUT -> OK",
                "GET " + INPUT + " wait=5000 -> NO_MESSAGE_AVAILABLE",
                "CLOSE " + INPUT + " -> OK",
                "CLOSE " + REPLY + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK",
                "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-013 commit before each next get; the task end commits the rest")
    void br013_commitTiming() {
        request("INQA00000000001");
        request("INQA00000000099");
        run();
        assertThat(mq.journal()).containsExactly(
                "OPEN " + ERROR_QUEUE + " OUTPUT -> OK",
                "OPEN " + INPUT + " INPUT_SHARED -> OK",
                "OPEN " + REPLY + " OUTPUT -> OK",
                "GET " + INPUT + " -> OK",
                "PUT " + REPLY + " -> OK",
                "COMMIT",
                "GET " + INPUT + " -> OK",
                "PUT " + REPLY + " -> OK",
                "COMMIT",
                "GET " + INPUT + " wait=5000 -> NO_MESSAGE_AVAILABLE",
                "CLOSE " + INPUT + " -> OK",
                "CLOSE " + REPLY + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK",
                "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-014 retrieve failure: 'CICS RETREIVE', unsigned RESP, RESP2 always zero, then end")
    void br014_retrieveFailure() {
        RunResult r = service.run(CicsRetrieve.failed(-27, 5));
        assertThat(errors()).containsExactly(
                errorRecord("CICS RETREIVE", "RESP: 0000002700000000END", "00", "00000", ""));
        assertThat(mq.journal()).containsExactly(
                "OPEN " + ERROR_QUEUE + " OUTPUT -> OK",
                "PUT " + ERROR_QUEUE + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK",
                "COMMIT");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-COACCT01-015 input queue open failure: 'INP MQOPEN ERR' and only the error queue is closed")
    void br015_inputOpenFailure() {
        mq.failNext(InMemoryMessageQueue.Op.OPEN, INPUT, MqStatus.failed(9, 4321));
        run();
        assertThat(errors()).containsExactly(errorRecord("", "INP MQOPEN ERR", "09", "04321", INPUT));
        assertThat(mq.journal()).containsExactly(
                "OPEN " + ERROR_QUEUE + " OUTPUT -> OK",
                "OPEN " + INPUT + " -> FAILED",
                "PUT " + ERROR_QUEUE + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK",
                "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-015 reply queue open failure: 'OUT MQOPEN ERR' with the reply queue name")
    void br015_outputOpenFailure() {
        mq.failNext(InMemoryMessageQueue.Op.OPEN, REPLY, MqStatus.failed(9, 4321));
        run();
        assertThat(errors()).containsExactly(errorRecord("", "OUT MQOPEN ERR", "09", "04321", REPLY));
    }

    @Test
    @DisplayName("BR-COACCT01-015 error queue open failure: record only on the job log")
    void br015_errorOpenFailure() {
        mq.failNext(InMemoryMessageQueue.Op.OPEN, ERROR_QUEUE, MqStatus.failed(9, 4321));
        request("INQA00000000001");
        RunResult r = run();
        String display = errorRecord("", "ERR MQOPEN ERR", "09", "04321", ERROR_QUEUE).substring(0, 113);
        assertThat(r.jobLog()).containsExactly(display);
        assertThat(errors()).isEmpty();
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).hasSize(1);
    }

    @Test
    @DisplayName("BR-COACCT01-016 error record is 113 characters of MQ-ERR-DISPLAY padded to 1000")
    void br016_errorLayout() {
        mq.failNext(InMemoryMessageQueue.Op.GET, INPUT, MqStatus.failed(-7, -3456));
        run();
        String record = errors().get(0);
        assertThat(record).hasSize(1000);
        assertThat(record.substring(113)).isBlank();
        assertThat(record.substring(0, 113))
                .isEqualTo(" ".repeat(25) + "  " + String.format("%-25s", "INP MQGET ERR:") + "  07  03456  "
                        + String.format("%-48s", INPUT));
    }

    @Test
    @DisplayName("BR-COACCT01-018 a failed input close restarts termination and is retried")
    void br018_transientCloseFailure() {
        mq.failNext(InMemoryMessageQueue.Op.CLOSE, INPUT, MqStatus.failed(9, 9102));
        RunResult r = run();
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
        assertThat(mq.journal()).containsSubsequence(
                "CLOSE " + INPUT + " -> FAILED",
                "CLOSE " + INPUT + " -> OK",
                "CLOSE " + REPLY + " -> OK",
                "CLOSE " + ERROR_QUEUE + " -> OK",
                "COMMIT");
        assertThat(errors()).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-018 a failed reply-queue close re-closes the closed input queue forever (runaway)")
    void br018_closeLoop() {
        service = service(new MqSettings(5000, ":", 5, 0, 0));
        mq.failNext(InMemoryMessageQueue.Op.CLOSE, REPLY, MqStatus.failed(9, 9102));
        request("INQA00000000001");
        RunResult r = run();
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RUNAWAY_ABEND);
        assertThat(mq.journal().stream().filter(j -> j.startsWith("CLOSE handle")).count()).isEqualTo(4);
        assertThat(mq.journal()).last().isEqualTo("BACKOUT");
        assertThat(replies()).containsExactly(padded(ACCOUNT_1_REPLY));
    }

    @Test
    @DisplayName("BR-COACCT01-018 an error-queue close failure writes 'MQCLOSE ERR', which the runaway backout discards")
    void br018_errorQueueCloseFailure() {
        service = service(new MqSettings(5000, ":", 5, 0, 0));
        mq.failNext(InMemoryMessageQueue.Op.CLOSE, ERROR_QUEUE, MqStatus.failed(9, 9102));
        RunResult r = run();
        assertThat(mq.journal()).contains("PUT " + ERROR_QUEUE + " -> OK");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RUNAWAY_ABEND);
        assertThat(errors()).isEmpty();
    }
}
