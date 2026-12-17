package com.example.modernization.poc.coacct01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.modernization.poc.common.InMemoryMessageQueues;
import com.example.modernization.poc.common.MessageQueues.Message;
import com.example.modernization.poc.common.MessageQueues.Result;
import com.example.modernization.shared.cobol.Pic;
import com.example.modernization.shared.record.AccountRecord;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Coacct01Test {

    static final String REQ_Q = "CARD.DEMO.REQUEST.ACCT";
    static final String REPLY_Q = "CARD.DEMO.REPLY.ACCT";
    static final String ERR_Q = "CARD.DEMO.ERROR";
    static final String ACCT_1 = "ACCOUNT ID : 00000000001ACCOUNT STATUS : YBALANCE : 00000001940{"
            + "CREDIT LIMIT : 00000020200{CASH LIMIT : 00000010200{OPEN DATE : 2014-11-20"
            + "EXPR DATE : 2025-05-20REIS DATE : 2025-05-20CREDIT BAL : 00000000000{"
            + "DEBIT BAL : 00000000000{GROUP ID :           ";

    private final InMemoryMessageQueues mq = new InMemoryMessageQueues();
    private final InMemoryAccountRepository accounts = InMemoryAccountRepository.fromSeed();
    private final List<String> jobLog = new ArrayList<>();
    private final Coacct01 program = new Coacct01(mq, accounts, jobLog::add);

    private static byte[] id(String s) {
        return Pic.x(s, 24).getBytes(StandardCharsets.US_ASCII);
    }

    private static Message req(String body, String msgId) {
        return new Message(id(msgId), id("C-" + msgId), body);
    }

    private static String pad1000(String s) {
        return Pic.x(s, 1000);
    }

    private static String errorRecord(String para, String msg, String cc, String rc, String queue) {
        return pad1000(Pic.x(para, 25) + "  " + Pic.x(msg, 25) + "  " + cc + "  " + rc + "  " + Pic.x(queue, 48));
    }

    private List<String> bodies(String queue) {
        return mq.messages(queue).stream().map(Message::body).toList();
    }

    @Test
    @DisplayName("BR-COACCT01-012 BR-COACCT01-013 BR-COACCT01-016 found account reply layout, 1000 bytes, ids copied")
    void foundAccountReply() {
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        program.run(REQ_Q);

        List<Message> replies = mq.messages(REPLY_Q);
        assertThat(replies).hasSize(1);
        assertThat(ACCT_1).hasSize(252);
        assertThat(replies.get(0).body()).isEqualTo(pad1000(ACCT_1)).hasSize(1000);
        assertThat(replies.get(0).msgId()).isEqualTo(id("M1"));
        assertThat(replies.get(0).correlId()).isEqualTo(id("C-M1"));
        assertThat(mq.messages(ERR_Q)).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-013 negative amounts are sent zoned with a J-R / } overpunch")
    void negativeAmountOverpunch() {
        assertThat(Coacct01.accountResponse(new AccountRecord(
                42, "N", new BigDecimal("-12.34"), BigDecimal.ZERO,
                new BigDecimal("-0.10"), "2020-01-01", "2021-01-01", "2022-01-01",
                BigDecimal.ZERO, BigDecimal.ZERO, "A000000000", "GRP1")))
                .contains("BALANCE : 00000000123M", "CASH LIMIT : 00000000001}", "GROUP ID : GRP1      ")
                .hasSize(252);
    }

    @Test
    @DisplayName("BR-COACCT01-010 invalid function gets 'INVALID REQUEST PARAMETERS ACCT ID : ...FUNCTION : ...'")
    void invalidFunctionReply() {
        mq.send(REQ_Q, req("INQB00000000001", "M1"));
        program.run(REQ_Q);

        assertThat(bodies(REPLY_Q)).containsExactly(
                pad1000("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQB"));
        assertThat("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQB").hasSize(63);
    }

    @Test
    @DisplayName("BR-COACCT01-010 BR-COACCT01-009 lower-case function and zero account are invalid requests")
    void invalidRequestVariants() {
        mq.send(REQ_Q, req("inqa00000000001", "M1"));
        mq.send(REQ_Q, req("INQA00000000000", "M2"));
        program.run(REQ_Q);

        assertThat(bodies(REPLY_Q)).containsExactly(
                pad1000("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : inqa"),
                pad1000("INVALID REQUEST PARAMETERS ACCT ID : 00000000000FUNCTION : INQA"));
    }

    @Test
    @DisplayName("BR-COACCT01-014 unknown account gets the 48-char not-found text")
    void notFoundReply() {
        mq.send(REQ_Q, req("INQA00000099999", "M1"));
        program.run(REQ_Q);

        assertThat(bodies(REPLY_Q)).containsExactly(pad1000("INVALID REQUEST PARAMETERS ACCT ID : 00000099999"));
    }

    @Test
    @DisplayName("BR-COACCT01-006 BR-COACCT01-021 requests are drained in order, syncpoint before each later GET")
    void drainLoopAndCommits() {
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        mq.send(REQ_Q, req("INQA00000000002", "M2"));
        program.run(REQ_Q);

        assertThat(mq.log()).containsExactly(
                "OPEN " + ERR_Q, "OPEN " + REQ_Q, "OPEN " + REPLY_Q,
                "GET " + REQ_Q, "PUT " + REPLY_Q,
                "COMMIT", "GET " + REQ_Q, "PUT " + REPLY_Q,
                "COMMIT", "GET " + REQ_Q,
                "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + ERR_Q,
                "COMMIT");
        assertThat(mq.messages(REPLY_Q)).extracting(m -> new String(m.msgId(), StandardCharsets.US_ASCII).trim())
                .containsExactly("M1", "M2");
        assertThat(mq.messages(REQ_Q)).isEmpty();
    }

    @Test
    @DisplayName("BR-COACCT01-005 request queue open failure: INP MQOPEN ERR on the error queue and the task ends")
    void inputQueueOpenFailure() {
        mq.failOpen(REQ_Q, new Result(2, 2085));
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQOPEN ERR", "02", "02085", REQ_Q));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "OPEN " + REQ_Q, "PUT " + ERR_Q,
                "CLOSE " + ERR_Q, "COMMIT");
        assertThat(mq.messages(REQ_Q)).hasSize(1);
    }

    @Test
    @DisplayName("BR-COACCT01-005 reply queue open failure: OUT MQOPEN ERR with the reply queue name")
    void replyQueueOpenFailure() {
        mq.failOpen(REPLY_Q, new Result(2, 2035));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "OUT MQOPEN ERR", "02", "02035", REPLY_Q));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "OPEN " + REQ_Q, "OPEN " + REPLY_Q, "PUT " + ERR_Q,
                "CLOSE " + REQ_Q, "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-017 BR-COACCT01-018 reply put failure: MQPUT ERR record carrying the request ids, task ends")
    void replyPutFailure() {
        mq.failPut(REPLY_Q, new Result(2, 2053));
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        mq.send(REQ_Q, req("INQA00000000002", "M2"));
        program.run(REQ_Q);

        List<Message> errors = mq.messages(ERR_Q);
        assertThat(errors).extracting(Message::body)
                .containsExactly(errorRecord("", "MQPUT ERR", "02", "02053", REPLY_Q));
        assertThat(errors.get(0).msgId()).isEqualTo(id("M1"));
        assertThat(errors.get(0).correlId()).isEqualTo(id("C-M1"));
        assertThat(mq.messages(REQ_Q)).extracting(m -> new String(m.msgId(), StandardCharsets.US_ASCII).trim())
                .containsExactly("M2");
        assertThat(mq.log()).endsWith("PUT " + REPLY_Q, "PUT " + ERR_Q,
                "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-002 trigger RETRIEVE failure: 'CICS RETREIVE' and RESP text with RESP2 always zero")
    void retrieveFailure() {
        program.run(CicsTrigger.failed(22, 7));

        assertThat(bodies(ERR_Q)).containsExactly(
                errorRecord("CICS RETREIVE", "RESP: 0000002200000000END", "00", "00000", ""));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "PUT " + ERR_Q, "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-004 error queue open failure is only written to the job log")
    void errorQueueOpenFailure() {
        mq.failOpen(ERR_Q, new Result(2, 2085));
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        program.run(REQ_Q);

        assertThat(jobLog).containsExactly(
                Pic.x("", 25) + "  " + Pic.x("ERR MQOPEN ERR", 25) + "  02  02085  " + Pic.x(ERR_Q, 48));
        assertThat(jobLog.get(0)).hasSize(113);
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-COACCT01-020 GET failure other than 2033: INP MQGET ERR: with the request queue name")
    void getFailure() {
        mq.failGet(REQ_Q, new Result(2, 2009));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQGET ERR:", "02", "02009", REQ_Q));
    }

    @Test
    @DisplayName("BR-COACCT01-020 a request longer than 1000 bytes fails the GET and stays queued")
    void oversizeRequest() {
        mq.send(REQ_Q, req("INQA00000000001" + "X".repeat(990), "M1"));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQGET ERR:", "02", "02080", REQ_Q));
        assertThat(mq.messages(REQ_Q)).hasSize(1);
    }

    @Test
    @DisplayName("BR-COACCT01-015 account read error: truncated 'ERROR WHILE READING ACCTF', RESP/RESP2, no reply")
    void accountReadError() {
        accounts.failWith(new IllegalStateException("io"));
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        program.run(REQ_Q);

        assertThat(mq.messages(REPLY_Q)).isEmpty();
        assertThat(bodies(ERR_Q)).containsExactly(
                errorRecord("", "ERROR WHILE READING ACCTF", "17", "00000", REQ_Q));
    }

    @Test
    @DisplayName("BR-COACCT01-008 a short request keeps positions 5-15 of the previous reply in the buffer")
    void shortRequestInheritsPreviousReply() {
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        mq.send(REQ_Q, req("INQB", "M2"));
        program.run(REQ_Q);

        assertThat(bodies(REPLY_Q)).containsExactly(
                pad1000(ACCT_1),
                pad1000("INVALID REQUEST PARAMETERS ACCT ID : UNT ID : 00FUNCTION : INQB"));
    }

    @Test
    @DisplayName("BR-COACCT01-009 non-numeric account characters with INQA abend the task (no commit)")
    void nonNumericKeyAbends() {
        mq.send(REQ_Q, req("INQA00000000001", "M1"));
        mq.send(REQ_Q, req("INQA", "M2"));

        assertThatThrownBy(() -> program.run(REQ_Q))
                .isInstanceOf(Coacct01.TransactionAbend.class)
                .extracting(e -> ((Coacct01.TransactionAbend) e).abendCode()).isEqualTo("ASRA");
        assertThat(mq.commits()).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COACCT01-019 error record that cannot be put goes to the job log as MQPUT ERR")
    void errorPutFailure() {
        mq.failOpen(REPLY_Q, new Result(2, 2035));
        mq.failPut(ERR_Q, new Result(2, 2051));
        program.run(REQ_Q);

        assertThat(jobLog).containsExactly(
                Pic.x("", 25) + "  " + Pic.x("MQPUT ERR", 25) + "  02  02051  " + Pic.x(ERR_Q, 48));
    }

    @Test
    @DisplayName("BR-COACCT01-022 a failed reply-queue close re-runs termination; persistent error-queue close failure is a runaway")
    void closeFailures() {
        InMemoryMessageQueues flaky = new InMemoryMessageQueues() {
            private int replyCloses;

            @Override
            public Result close(String queueName) {
                Result r = super.close(queueName);
                if (queueName.equals(REPLY_Q) && replyCloses++ == 0) {
                    return new Result(2, 2019);
                }
                return r;
            }
        };
        new Coacct01(flaky, accounts, jobLog::add).run(REQ_Q);
        assertThat(flaky.log()).endsWith("GET " + REQ_Q,
                "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + ERR_Q,
                "COMMIT");
        assertThat(flaky.messages(ERR_Q)).isEmpty();

        InMemoryMessageQueues stuck = new InMemoryMessageQueues() {
            @Override
            public Result close(String queueName) {
                Result r = super.close(queueName);
                return queueName.equals(ERR_Q) ? new Result(2, 2019) : r;
            }
        };
        assertThatThrownBy(() -> new Coacct01(stuck, accounts, jobLog::add).run(REQ_Q))
                .isInstanceOf(Coacct01.TransactionAbend.class);
        assertThat(stuck.messages(ERR_Q)).first().extracting(Message::body)
                .isEqualTo(errorRecord("", "MQCLOSE ERR", "02", "02019", ERR_Q));
        assertThat(stuck.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COACCT01-003 replies always go to CARD.DEMO.REPLY.ACCT")
    void replyQueueIsFixed() {
        mq.send("ANY.TRIGGER.QUEUE", req("INQA00000000002", "M1"));
        program.run("ANY.TRIGGER.QUEUE");

        assertThat(mq.messages(REPLY_Q)).hasSize(1);
        assertThat(accounts.size()).isEqualTo(50);
    }
}
