package com.example.modernization.poc.codate01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.modernization.poc.common.InMemoryMessageQueues;
import com.example.modernization.poc.common.MessageQueues.Message;
import com.example.modernization.poc.common.MessageQueues.Result;
import com.example.modernization.shared.cobol.Pic;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Codate01Test {

    static final String REQ_Q = "CARD.DEMO.REQUEST.DATE";
    static final String REPLY_Q = "CARD.DEMO.REPLY.DATE";
    static final String ERR_Q = "CARD.DEMO.ERROR";
    static final String REPLY = "SYSTEM DATE : 12-17-2026SYSTEM TIME : 07:04:09";

    private final InMemoryMessageQueues mq = new InMemoryMessageQueues();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-17T07:04:09.987Z"), ZoneId.of("UTC"));
    private final List<String> console = new ArrayList<>();
    private final Codate01 program = new Codate01(mq, clock, console::add);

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
    @DisplayName("BR-CODATE01-001 requests are read from the queue named by the trigger and answered")
    void servesTriggerQueue() {
        mq.send("SOME.TRIGGERED.QUEUE", req("DATE", "M1"));
        program.run("SOME.TRIGGERED.QUEUE");

        assertThat(mq.log()).startsWith("OPEN " + ERR_Q, "OPEN SOME.TRIGGERED.QUEUE", "OPEN " + REPLY_Q,
                "GET SOME.TRIGGERED.QUEUE");
        assertThat(bodies(REPLY_Q)).containsExactly(pad1000(REPLY));
        assertThat(mq.messages("SOME.TRIGGERED.QUEUE")).isEmpty();
    }

    @Test
    @DisplayName("BR-CODATE01-001 BR-CODATE01-011 RETRIEVE failure: 'CICS RETRIEVE' and RESP text with RESP2 zero")
    void retrieveFailure() {
        program.run(CicsTrigger.failed(16, 1));

        assertThat(bodies(ERR_Q)).containsExactly(
                errorRecord("CICS RETRIEVE", "RESP: 0000001600000000END", "00", "00000", ""));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "PUT " + ERR_Q, "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-CODATE01-004 reply is MM-DD-YYYY + HH:MM:SS with no separator, padded to 1000")
    void replyFormat() {
        assertThat(Codate01.dateReply(LocalDateTime.of(2026, 1, 2, 23, 5, 7, 999_000_000)))
                .isEqualTo("SYSTEM DATE : 01-02-2026SYSTEM TIME : 23:05:07");
        mq.send(REQ_Q, req("x", "M1"));
        program.run(REQ_Q);
        assertThat(bodies(REPLY_Q).get(0)).hasSize(1000).startsWith(REPLY + " ");
        assertThat(REPLY).hasSize(46);
    }

    @Test
    @DisplayName("BR-CODATE01-005 BR-CODATE01-006 any message gets a reply carrying its MsgId and CorrelId")
    void anyRequestAndIds() {
        mq.send(REQ_Q, req("", "M1"));
        mq.send(REQ_Q, req("INQA00000000001 not a date request", "M2"));
        program.run(REQ_Q);

        List<Message> replies = mq.messages(REPLY_Q);
        assertThat(replies).extracting(Message::body).containsExactly(pad1000(REPLY), pad1000(REPLY));
        assertThat(replies.get(1).msgId()).isEqualTo(id("M2"));
        assertThat(replies.get(1).correlId()).isEqualTo(id("C-M2"));
    }

    @Test
    @DisplayName("BR-CODATE01-007 syncpoint before each later GET; ends after the 2033 wait and closes queues")
    void loopAndCommits() {
        mq.send(REQ_Q, req("a", "M1"));
        mq.send(REQ_Q, req("b", "M2"));
        program.run(REQ_Q);

        assertThat(mq.log()).containsExactly(
                "OPEN " + ERR_Q, "OPEN " + REQ_Q, "OPEN " + REPLY_Q,
                "GET " + REQ_Q, "PUT " + REPLY_Q,
                "COMMIT", "GET " + REQ_Q, "PUT " + REPLY_Q,
                "COMMIT", "GET " + REQ_Q,
                "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + ERR_Q,
                "COMMIT");
    }

    @Test
    @DisplayName("BR-CODATE01-008 a request over 1000 bytes is an INP MQGET ERR: and stays queued")
    void oversizeRequest() {
        mq.send(REQ_Q, req("X".repeat(1001), "M1"));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQGET ERR:", "02", "02080", REQ_Q));
        assertThat(mq.messages(REQ_Q)).hasSize(1);
        assertThat(mq.messages(REPLY_Q)).isEmpty();
    }

    @Test
    @DisplayName("BR-CODATE01-009 error report is a 113-char layout padded to 1000")
    void errorLayout() {
        MqErrorRecord r = new MqErrorRecord();
        r.returnMessage("INP MQOPEN ERR");
        r.conditionCode(2);
        r.reasonCode(102085);
        r.queueName(REQ_Q);
        assertThat(r.render()).hasSize(113).isEqualTo(
                " ".repeat(25) + "  " + "INP MQOPEN ERR           " + "  02  02085  " + Pic.x(REQ_Q, 48));
    }

    @Test
    @DisplayName("BR-CODATE01-010 request queue open failure is reported and the service ends")
    void inputOpenFailure() {
        mq.failOpen(REQ_Q, new Result(2, 2085));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQOPEN ERR", "02", "02085", REQ_Q));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "OPEN " + REQ_Q, "PUT " + ERR_Q,
                "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-CODATE01-010 reply queue open failure is reported with the reply queue name")
    void replyOpenFailure() {
        mq.failOpen(REPLY_Q, new Result(2, 2035));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "OUT MQOPEN ERR", "02", "02035", REPLY_Q));
        assertThat(mq.log()).endsWith("CLOSE " + REQ_Q, "CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-CODATE01-010 GET failure is reported as INP MQGET ERR:")
    void getFailure() {
        mq.failGet(REQ_Q, new Result(2, 2009));
        program.run(REQ_Q);

        assertThat(bodies(ERR_Q)).containsExactly(errorRecord("", "INP MQGET ERR:", "02", "02009", REQ_Q));
    }

    @Test
    @DisplayName("BR-CODATE01-010 BR-CODATE01-013 reply put failure: MQPUT ERR, request consumed and committed, no reply")
    void replyPutFailure() {
        mq.failPut(REPLY_Q, new Result(2, 2053));
        mq.send(REQ_Q, req("a", "M1"));
        mq.send(REQ_Q, req("b", "M2"));
        program.run(REQ_Q);

        List<Message> errors = mq.messages(ERR_Q);
        assertThat(errors).extracting(Message::body)
                .containsExactly(errorRecord("", "MQPUT ERR", "02", "02053", REPLY_Q));
        assertThat(errors.get(0).msgId()).isEqualTo(id("M1"));
        assertThat(mq.messages(REQ_Q)).hasSize(1);
        assertThat(mq.log()).endsWith("CLOSE " + ERR_Q, "COMMIT");
    }

    @Test
    @DisplayName("BR-CODATE01-010 an error report that cannot be put goes to the console as MQPUT ERR")
    void errorPutFailure() {
        mq.failOpen(REQ_Q, new Result(2, 2085));
        mq.failPut(ERR_Q, new Result(2, 2051));
        program.run(REQ_Q);

        assertThat(console).containsExactly(
                Pic.x("", 25) + "  " + Pic.x("MQPUT ERR", 25) + "  02  02051  " + Pic.x(ERR_Q, 48));
    }

    @Test
    @DisplayName("BR-CODATE01-003 error queue open failure goes only to the console")
    void errorQueueOpenFailure() {
        mq.failOpen(ERR_Q, new Result(2, 2085));
        mq.send(REQ_Q, req("a", "M1"));
        program.run(REQ_Q);

        assertThat(console).containsExactly(
                Pic.x("", 25) + "  " + Pic.x("ERR MQOPEN ERR", 25) + "  02  02085  " + Pic.x(ERR_Q, 48));
        assertThat(mq.log()).containsExactly("OPEN " + ERR_Q, "COMMIT");
        assertThat(mq.messages(REQ_Q)).hasSize(1);
    }

    @Test
    @DisplayName("BR-CODATE01-012 close failures restart shutdown; a persistent error-queue close failure is a runaway")
    void closeFailures() {
        InMemoryMessageQueues flaky = new InMemoryMessageQueues() {
            private int inputCloses;

            @Override
            public Result close(String queueName) {
                Result r = super.close(queueName);
                if (queueName.equals(REQ_Q) && inputCloses++ == 0) {
                    return new Result(2, 2019);
                }
                return r;
            }
        };
        new Codate01(flaky, clock, console::add).run(REQ_Q);
        assertThat(flaky.log()).endsWith("GET " + REQ_Q,
                "CLOSE " + REQ_Q, "CLOSE " + REQ_Q, "CLOSE " + REPLY_Q, "CLOSE " + ERR_Q, "COMMIT");
        assertThat(flaky.messages(ERR_Q)).isEmpty();
        assertThat(console).isEmpty();

        InMemoryMessageQueues stuck = new InMemoryMessageQueues() {
            @Override
            public Result close(String queueName) {
                Result r = super.close(queueName);
                return queueName.equals(ERR_Q) ? new Result(2, 2019) : r;
            }
        };
        assertThatThrownBy(() -> new Codate01(stuck, clock, console::add).run(REQ_Q))
                .isInstanceOf(Codate01.TransactionAbend.class);
        assertThat(stuck.messages(ERR_Q)).first().extracting(Message::body)
                .isEqualTo(errorRecord("", "MQCLOSE ERR", "02", "02019", ERR_Q));
        assertThat(stuck.commits()).isZero();
    }

    @Test
    @DisplayName("BR-CODATE01-002 replies always go to CARD.DEMO.REPLY.DATE")
    void replyQueueFixed() {
        mq.send(REQ_Q, req("a", "M1"));
        program.run(REQ_Q);
        assertThat(mq.messages(REPLY_Q)).hasSize(1);
    }
}
