package com.example.modernization.poc.mq;

import static com.example.modernization.poc.mq.MqTestSupport.ERROR_QUEUE;
import static com.example.modernization.poc.mq.MqTestSupport.errorRecord;
import static com.example.modernization.poc.mq.MqTestSupport.padded;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Codate01ServiceTest {
    private static final String INPUT = "CARD.DEMO.REQUEST.DATE";
    private static final String REPLY = "CARD.DEMO.REPLY.DATE";
    private static final Instant NOW = Instant.parse("2026-12-17T17:42:05.789Z");
    private static final String REPLY_TEXT = "SYSTEM DATE : 12-17-2026SYSTEM TIME : 17:42:05";

    private InMemoryMessageQueue mq;
    private int sent;

    @BeforeEach
    void setUp() {
        mq = new InMemoryMessageQueue();
    }

    private Codate01Service service(Clock clock, MqSettings settings) {
        return new Codate01Service(mq, QueueNames.legacy(), settings, clock);
    }

    private RunResult run() {
        return service(Clock.fixed(NOW, ZoneOffset.UTC), MqSettings.legacy()).run(CicsRetrieve.normal(INPUT));
    }

    private void request(String payload) {
        sent++;
        mq.send(INPUT, MqMessage.text(payload, "MSG-" + sent, "CORR-" + sent, "CLIENT.REPLY.Q"));
    }

    private List<String> replies() {
        return mq.messages(REPLY).stream().map(MqMessage::payload).toList();
    }

    private List<String> errors() {
        return mq.messages(ERROR_QUEUE).stream().map(MqMessage::payload).toList();
    }

    @Test
    @DisplayName("BR-CODATE01-002 reply is 'SYSTEM DATE : ' MM-DD-YYYY 'SYSTEM TIME : ' HH:MM:SS, 46 characters padded to 1000")
    void br002_layout() {
        request("DATE");
        run();
        assertThat(REPLY_TEXT).hasSize(46);
        assertThat(replies()).containsExactly(padded(REPLY_TEXT));
    }

    @Test
    @DisplayName("BR-CODATE01-002 the time is the clock zone's local time, seconds truncated")
    void br002_localTime() {
        request("DATE");
        service(Clock.fixed(Instant.parse("2027-01-01T05:59:59.999Z"), ZoneId.of("America/Chicago")),
                MqSettings.legacy()).run(CicsRetrieve.normal(INPUT));
        assertThat(replies()).containsExactly(padded("SYSTEM DATE : 12-31-2026SYSTEM TIME : 23:59:59"));
    }

    @Test
    @DisplayName("BR-CODATE01-002 the time separator is configuration (TIMESEP default not in the code)")
    void br002_timeSeparator() {
        request("DATE");
        service(Clock.fixed(NOW, ZoneOffset.UTC), new MqSettings(5000, ".", 100, 0, 0))
                .run(CicsRetrieve.normal(INPUT));
        assertThat(replies()).containsExactly(padded("SYSTEM DATE : 12-17-2026SYSTEM TIME : 17.42.05"));
    }

    @Test
    @DisplayName("BR-CODATE01-001 any request content or length gets a date/time reply")
    void br001_noValidation() {
        request("");
        request("INQA00000000001");
        request("garbage");
        request("Z".repeat(1000));
        run();
        assertThat(replies()).containsExactly(padded(REPLY_TEXT), padded(REPLY_TEXT), padded(REPLY_TEXT),
                padded(REPLY_TEXT));
        assertThat(errors()).isEmpty();
    }

    @Test
    @DisplayName("BR-CODATE01-005 replies go to CARD.DEMO.REPLY.DATE, not to the reply-to queue")
    void br005_fixedReplyQueue() {
        request("DATE");
        run();
        assertThat(mq.messages("CLIENT.REPLY.Q")).isEmpty();
        assertThat(replies()).hasSize(1);
    }

    @Test
    @DisplayName("BR-CODATE01-006 reply keeps the request's message id and correlation id, string format")
    void br006_identity() {
        request("DATE");
        run();
        MqMessage reply = mq.messages(REPLY).get(0);
        assertThat(reply.messageId()).isEqualTo("MSG-1");
        assertThat(reply.correlationId()).isEqualTo("CORR-1");
        assertThat(reply.format()).isEqualTo(MqMessage.FORMAT_STRING);
    }

    @Test
    @DisplayName("BR-CODATE01-007 each get waits 5000 ms; the loop stops on the first empty wait")
    void br007_polling() {
        request("A");
        request("B");
        RunResult r = run();
        assertThat(mq.requestedWaits()).containsExactly(5000L);
        assertThat(replies()).hasSize(2);
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-CODATE01-008 get failure: 'INP MQGET ERR:' with the input queue on the error queue, program ends")
    void br008_getFailure() {
        mq.failNext(InMemoryMessageQueue.Op.GET, INPUT, MqStatus.failed(9, 6102));
        request("DATE");
        RunResult r = run();
        assertThat(errors()).containsExactly(errorRecord("", "INP MQGET ERR:", "09", "06102", INPUT));
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).hasSize(1);
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-CODATE01-009 commit before each next get; the task end commits the rest")
    void br009_commitTiming() {
        request("A");
        run();
        assertThat(mq.journal()).containsExactly(
                "OPEN " + ERROR_QUEUE + " OUTPUT -> OK",
                "OPEN " + INPUT + " INPUT_SHARED -> OK",
                "OPEN " + REPLY + " OUTPUT -> OK",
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
    @DisplayName("BR-CODATE01-010 retrieve failure: step 'CICS RETRIEVE', RESP2 always zero")
    void br010_retrieveFailure() {
        service(Clock.fixed(NOW, ZoneOffset.UTC), MqSettings.legacy()).run(CicsRetrieve.failed(43, 1));
        assertThat(errors()).containsExactly(
                errorRecord("CICS RETRIEVE", "RESP: 0000004300000000END", "00", "00000", ""));
    }

    @Test
    @DisplayName("BR-CODATE01-011 reply queue open failure: 'OUT MQOPEN ERR' with CARD.DEMO.REPLY.DATE")
    void br011_outputOpenFailure() {
        mq.failNext(InMemoryMessageQueue.Op.OPEN, REPLY, MqStatus.failed(9, 4321));
        run();
        assertThat(errors()).containsExactly(errorRecord("", "OUT MQOPEN ERR", "09", "04321", REPLY));
        assertThat(mq.journal()).containsSubsequence("CLOSE " + INPUT + " -> OK", "CLOSE " + ERROR_QUEUE + " -> OK");
    }

    @Test
    @DisplayName("BR-CODATE01-013 reply put failure: 'MQPUT ERR' with the reply queue on the error queue, program ends")
    void br013_putFailure() {
        mq.failNext(InMemoryMessageQueue.Op.PUT, REPLY, MqStatus.failed(9, 5307));
        request("A");
        request("B");
        RunResult r = run();
        assertThat(errors()).containsExactly(errorRecord("", "MQPUT ERR", "09", "05307", REPLY));
        assertThat(replies()).isEmpty();
        assertThat(mq.messages(INPUT)).extracting(MqMessage::payload).containsExactly("B");
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
    }

    @Test
    @DisplayName("BR-CODATE01-014 a failed input close is retried by restarting termination")
    void br014_closeRetry() {
        mq.failNext(InMemoryMessageQueue.Op.CLOSE, INPUT, MqStatus.failed(9, 9102));
        RunResult r = run();
        assertThat(r.ending()).isEqualTo(RunResult.Ending.RETURN);
        assertThat(mq.journal()).containsSubsequence("CLOSE " + INPUT + " -> FAILED", "CLOSE " + INPUT + " -> OK");
    }
}
