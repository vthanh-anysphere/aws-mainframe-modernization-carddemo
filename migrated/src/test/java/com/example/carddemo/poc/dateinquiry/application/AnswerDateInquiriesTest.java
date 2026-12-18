package com.example.carddemo.poc.dateinquiry.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.dateinquiry.adapter.memory.InMemoryQueueManager;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Transaction CDRD end to end over the in-memory queue manager and a scripted CICS clock. Characterisation tests
 * derived from app/app-vsam-mq/cbl/CODATE01.cbl: CICS and MQ cannot run here, so there are no golden captures.
 */
class AnswerDateInquiriesTest {

    /** The request queue the module README defines (app/app-vsam-mq/README.md:53); the program takes it from the trigger. */
    static final String REQUEST_QUEUE = "CARDDEMO.REQUEST.QUEUE";
    /** CODATE01.cbl:147. */
    static final String REPLY_QUEUE = "CARD.DEMO.REPLY.DATE";
    /** CODATE01.cbl:243. */
    static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    /** CODATE01.cbl:147, 243 and 285 (MOVE 5000 TO MQGMO-WAITINTERVAL); ':' is the assumed TIMESEP default (CODATE01.cbl:352). */
    static final ServiceSettings LEGACY = new ServiceSettings(REPLY_QUEUE, ERROR_QUEUE, Duration.ofMillis(5000), ":");
    /**
     * The outcome of a successful call in these tests. CMQV is not in the export, so -1 stands for "whatever the queue
     * manager returns": it is no MQ value, and no assertion in this class depends on it.
     */
    static final MqOutcome PLACEHOLDER_OK = MqOutcome.succeeded(-1, -1);
    /** DEFINETIME(23/03/23 15:10:46) of DEFINE PROGRAM(CODATE01) (app/app-vsam-mq/csd/CRDDEMOM.csd:14). */
    static final LocalDateTime CSD_DEFINE_TIME = LocalDateTime.of(2023, 3, 23, 15, 10, 46);

    static AnswerDateInquiries service(InMemoryQueueManager mq, TriggerSource trigger, CicsClock clock) {
        return new AnswerDateInquiries(trigger, mq.requestQueue(), mq.replyQueue(), mq.errorQueue(), clock, mq.unitOfWork(), LEGACY);
    }

    static CicsClock fixedClock() {
        return () -> CSD_DEFINE_TIME;
    }

    @Test
    @DisplayName("BR-CODATE01-001 BR-CODATE01-009 BR-CODATE01-010 open order, a syncpoint before every get but the first, close order")
    void requestReplyCycle() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        // The requester names its own reply queue; CODATE01 ignores it (CODATE01.cbl:147).
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "MSG-1", "CORREL-1", "CARD.DEMO.REPLY.ACCT"));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "MSG-2", "CORREL-2", "CARD.DEMO.REPLY.ACCT"));

        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), fixedClock()).run();

        assertThat(mq.journal()).containsExactly(
                "MQOPEN CARD.DEMO.ERROR", "RETRIEVE", "MQOPEN CARDDEMO.REQUEST.QUEUE", "MQOPEN CARD.DEMO.REPLY.DATE",
                "MQGET CARDDEMO.REQUEST.QUEUE", "MQPUT CARD.DEMO.REPLY.DATE",
                "SYNCPOINT", "MQGET CARDDEMO.REQUEST.QUEUE", "MQPUT CARD.DEMO.REPLY.DATE",
                "SYNCPOINT", "MQGET CARDDEMO.REQUEST.QUEUE",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.DATE", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(run).isEqualTo(new ServiceRun(ServiceRun.Ending.NO_MORE_MESSAGES, List.of(), 2));
        assertThat(mq.delivered("CARD.DEMO.REPLY.ACCT")).isEmpty();
        assertThat(mq.delivered(ERROR_QUEUE)).isEmpty();
    }

    @Test
    @DisplayName("BR-CODATE01-009 BR-CODATE01-010 no request at all: no syncpoint, queues closed, normal end")
    void emptyQueue() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), fixedClock()).run();
        assertThat(mq.journal()).doesNotContain("SYNCPOINT").endsWith("MQGET CARDDEMO.REQUEST.QUEUE",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.DATE", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.NO_MORE_MESSAGES);
        assertThat(run.messagesCounted()).isZero();
    }

    @Test
    @DisplayName("BR-CODATE01-007 each reply is 1000 characters and carries the request's message id and correlation id")
    void replyCorrelation() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "MSG-1", "CORREL-1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "MSG-2", "CORREL-2", ""));

        service(mq, mq.trigger(REQUEST_QUEUE), fixedClock()).run();

        assertThat(mq.replies()).extracting(ReplyMessage::messageId).containsExactly("MSG-1", "MSG-2");
        assertThat(mq.replies()).extracting(ReplyMessage::correlationId).containsExactly("CORREL-1", "CORREL-2");
        assertThat(mq.replies()).allSatisfy(r -> assertThat(r.body()).hasSize(1000));
    }

    @Test
    @DisplayName("BR-CODATE01-004 BR-CODATE01-006 any content, empty or 1000 characters, gets the same date reply")
    void anyRequestGetsAReply() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        // The README request layout (app/app-vsam-mq/README.md:101-104), an empty message, a full buffer, an account request.
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE" + "REQ00001", "M1", "C1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("", "M2", "C2", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("X".repeat(1000), "M3", "C3", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "M4", "C4", ""));

        ServiceRun run = service(mq, mq.trigger(REQUEST_QUEUE), fixedClock()).run();

        assertThat(mq.delivered(REPLY_QUEUE)).extracting(String::stripTrailing)
                .containsOnly("SYSTEM DATE : 03-23-2023SYSTEM TIME : 15:10:46").hasSize(4);
        assertThat(run.messagesCounted()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-CODATE01-005 ASKTIME is issued for each request, at the moment it is processed")
    void askTimePerRequest() {
        InMemoryQueueManager mq = new InMemoryQueueManager(PLACEHOLDER_OK);
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "M1", "C1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("DATE", "M2", "C2", ""));
        Deque<LocalDateTime> times = new ArrayDeque<>(List.of(CSD_DEFINE_TIME, CSD_DEFINE_TIME.plusSeconds(14)));

        service(mq, mq.trigger(REQUEST_QUEUE), times::removeFirst).run();

        assertThat(times).isEmpty();
        assertThat(mq.delivered(REPLY_QUEUE)).extracting(r -> r.substring(38, 46)).containsExactly("15:10:46", "15:11:00");
    }
}
