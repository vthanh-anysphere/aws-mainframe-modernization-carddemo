package com.example.carddemo.poc.accountinquiry.application;

import static com.example.carddemo.poc.accountinquiry.application.AnswerAccountInquiriesTest.ERROR_QUEUE;
import static com.example.carddemo.poc.accountinquiry.application.AnswerAccountInquiriesTest.REPLY_QUEUE;
import static com.example.carddemo.poc.accountinquiry.application.AnswerAccountInquiriesTest.REQUEST_QUEUE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.carddemo.poc.accountinquiry.adapter.memory.InMemoryQueueManager;
import com.example.carddemo.poc.accountinquiry.adapter.memory.InMemoryQueueManager.Call;
import java.math.BigDecimal;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;

/**
 * The error paths of COACCT01. MQ completion and reason codes and CICS RESP values are not in the export, so every
 * code here is an arbitrary int chosen by jqwik: the properties hold for any value the queue manager returns.
 * Expected error records are built from the field list of BR-COACCT01-012, not from the production layout.
 */
class AnswerAccountInquiriesFailureTest {

    @Property(tries = 200)
    @Label("BR-COACCT01-003 the error queue cannot be opened: the record is only DISPLAYed and the task ends")
    void errorQueueOpenFails(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.OPEN, ERROR_QUEUE, MqOutcome.failed(cc, rc));

        ServiceRun run = service(mq).run();

        assertThat(mq.journal()).containsExactly("MQOPEN CARD.DEMO.ERROR");
        assertThat(run.displayed()).containsExactly(display("", "ERR MQOPEN ERR", cc, rc, ERROR_QUEUE));
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.STOPPED_ON_ERROR);
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-002 the trigger cannot be read: 'CICS RETREIVE' record with the error-queue open's codes")
    void triggerFails(@ForAll int resp, @ForAll int resp2, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));

        ServiceRun run = service(mq, mq.failedTrigger(resp, resp2)).run();

        assertThat(mq.journal()).containsExactly("MQOPEN CARD.DEMO.ERROR", "RETRIEVE", "MQPUT CARD.DEMO.ERROR", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(
                display("CICS RETREIVE", "RESP: " + digits(resp, 8) + "00000000END", okCc, okRc, "")));
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.STOPPED_ON_ERROR);
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-003 the request queue cannot be opened: 'INP MQOPEN ERR' and the request queue name")
    void requestQueueOpenFails(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.OPEN, REQUEST_QUEUE, MqOutcome.failed(cc, rc));

        service(mq).run();

        assertThat(mq.journal()).containsExactly("MQOPEN CARD.DEMO.ERROR", "RETRIEVE", "MQOPEN CARDDEMO.REQUEST.QUEUE",
                "MQPUT CARD.DEMO.ERROR", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "INP MQOPEN ERR", cc, rc, REQUEST_QUEUE)));
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-003 the reply queue cannot be opened: 'OUT MQOPEN ERR' and CARD.DEMO.REPLY.ACCT")
    void replyQueueOpenFails(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.OPEN, REPLY_QUEUE, MqOutcome.failed(cc, rc));

        service(mq).run();

        assertThat(mq.journal()).containsExactly("MQOPEN CARD.DEMO.ERROR", "RETRIEVE", "MQOPEN CARDDEMO.REQUEST.QUEUE",
                "MQOPEN CARD.DEMO.REPLY.ACCT", "MQPUT CARD.DEMO.ERROR", "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "OUT MQOPEN ERR", cc, rc, REPLY_QUEUE)));
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-013 a get that fails for another reason than no message: 'INP MQGET ERR:' and the service stops")
    void getFails(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "M1", "C1", ""));
        mq.failNext(Call.GET, REQUEST_QUEUE, MqOutcome.failed(cc, rc));

        ServiceRun run = service(mq).run();

        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "INP MQGET ERR:", cc, rc, REQUEST_QUEUE)));
        assertThat(mq.delivered(REPLY_QUEUE)).isEmpty();
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.STOPPED_ON_ERROR);
        assertThat(run.messagesCounted()).isZero();
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-010 an account read error: no reply, RESP and RESP2 cut to 2 and 5 digits, request queue name, stop")
    void accountReadFails(@ForAll int resp, @ForAll int resp2, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "M1", "C1", ""));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000002", "M2", "C2", ""));

        ServiceRun run = new AnswerAccountInquiries(mq.trigger(REQUEST_QUEUE), mq.requestQueue(), mq.replyQueue(), mq.errorQueue(),
                id -> new AccountRead.Failed(resp, resp2), mq.unitOfWork(), AnswerAccountInquiriesTest.LEGACY).run();

        assertThat(mq.delivered(REPLY_QUEUE)).isEmpty();
        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "ERROR WHILE READING ACCTF", resp, resp2, REQUEST_QUEUE)));
        assertThat(mq.journal()).filteredOn(e -> e.startsWith("MQGET")).hasSize(1);
        assertThat(run.ending()).isEqualTo(ServiceRun.Ending.STOPPED_ON_ERROR);
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-011 a reply that cannot be put: 'MQPUT ERR' and CARD.DEMO.REPLY.ACCT go to the error queue, stop")
    void replyPutFails(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.enqueue(REQUEST_QUEUE, new RequestMessage("INQA00000000001", "M1", "C1", ""));
        mq.failNext(Call.PUT, REPLY_QUEUE, MqOutcome.failed(cc, rc));

        ServiceRun run = service(mq).run();

        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "MQPUT ERR", cc, rc, REPLY_QUEUE)));
        assertThat(run.messagesCounted()).isZero();
        assertThat(mq.journal()).doesNotContain("SYNCPOINT");
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-012 an error record that cannot be put is DISPLAYed with 'MQPUT ERR' and CARD.DEMO.ERROR")
    void errorPutFails(@ForAll int cc, @ForAll int rc, @ForAll int putCc, @ForAll int putRc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.OPEN, REQUEST_QUEUE, MqOutcome.failed(cc, rc));
        mq.failNext(Call.PUT, ERROR_QUEUE, MqOutcome.failed(putCc, putRc));

        ServiceRun run = service(mq).run();

        assertThat(mq.delivered(ERROR_QUEUE)).isEmpty();
        assertThat(run.displayed()).containsExactly(display("", "MQPUT ERR", putCc, putRc, ERROR_QUEUE));
        assertThat(mq.journal()).endsWith("MQPUT CARD.DEMO.ERROR", "MQCLOSE CARD.DEMO.ERROR");
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-015 a failed request-queue close is not reported and shutdown restarts with every queue still flagged open")
    void requestQueueCloseFailsOnce(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.CLOSE, REQUEST_QUEUE, MqOutcome.failed(cc, rc));

        ServiceRun run = service(mq).run();

        assertThat(mq.journal()).endsWith("MQGET CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARDDEMO.REQUEST.QUEUE",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.ACCT", "MQCLOSE CARD.DEMO.ERROR");
        assertThat(mq.delivered(ERROR_QUEUE)).isEmpty();
        assertThat(run.displayed()).isEmpty();
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-015 a failed error-queue close is reported to the error queue itself, then shutdown restarts")
    void errorQueueCloseFailsOnce(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.CLOSE, ERROR_QUEUE, MqOutcome.failed(cc, rc));

        service(mq).run();

        assertThat(mq.delivered(ERROR_QUEUE)).containsExactly(record(display("", "MQCLOSE ERR", cc, rc, ERROR_QUEUE)));
        assertThat(mq.journal()).endsWith("MQCLOSE CARD.DEMO.ERROR", "MQPUT CARD.DEMO.ERROR",
                "MQCLOSE CARDDEMO.REQUEST.QUEUE", "MQCLOSE CARD.DEMO.REPLY.ACCT", "MQCLOSE CARD.DEMO.ERROR");
    }

    @Property(tries = 200)
    @Label("BR-COACCT01-015 a reply-queue close that fails again on restart stops; MQ-ERR-DISPLAY names the request queue")
    void replyQueueCloseKeepsFailing(@ForAll int cc, @ForAll int rc, @ForAll int okCc, @ForAll int okRc) {
        InMemoryQueueManager mq = new InMemoryQueueManager(MqOutcome.succeeded(okCc, okRc));
        mq.failNext(Call.CLOSE, REPLY_QUEUE, MqOutcome.failed(cc, rc));
        mq.failNext(Call.CLOSE, REPLY_QUEUE, MqOutcome.failed(cc, rc));

        assertThatThrownBy(() -> service(mq).run())
                .isInstanceOf(ShutdownRestartException.class)
                .hasMessageEndingWith(display("", "MQCLOSE ERR", cc, rc, REQUEST_QUEUE));
    }

    private static AnswerAccountInquiries service(InMemoryQueueManager mq) {
        return service(mq, mq.trigger(REQUEST_QUEUE));
    }

    private static AnswerAccountInquiries service(InMemoryQueueManager mq, TriggerSource trigger) {
        return AnswerAccountInquiriesTest.service(mq, trigger, AnswerAccountInquiriesTest.exportFile());
    }

    /** BR-COACCT01-012: 1-25 source, 2 spaces, 28-52 message, 2 spaces, 2-digit code, 2 spaces, 5-digit code, 2 spaces, queue. */
    static String display(String source, String message, int conditionCode, int reasonCode, String queue) {
        return pad(source, 25) + "  " + pad(message, 25) + "  " + digits(conditionCode, 2) + "  " + digits(reasonCode, 5) + "  " + pad(queue, 48);
    }

    static String record(String display) {
        return pad(display, 1000);
    }

    static String digits(int value, int width) {
        String all = "0".repeat(width) + BigDecimal.valueOf(value).abs().toBigInteger();
        return all.substring(all.length() - width);
    }

    private static String pad(String text, int width) {
        return (text + " ".repeat(width)).substring(0, width);
    }
}
