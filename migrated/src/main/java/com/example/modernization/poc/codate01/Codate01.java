package com.example.modernization.poc.codate01;

import com.example.modernization.poc.common.MessageQueues;
import com.example.modernization.poc.common.MessageQueues.GetResult;
import com.example.modernization.poc.common.MessageQueues.Message;
import com.example.modernization.poc.common.MessageQueues.Result;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.cobol.Pic;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CODATE01 (app/app-vsam-mq/cbl/CODATE01.cbl), transaction CDRD: MQ-triggered date service. Drains the
 * triggering queue and answers every message with the region date and time on CARD.DEMO.REPLY.DATE;
 * failures are reported on CARD.DEMO.ERROR. One call of {@link #run} is one CICS task; a normal end
 * commits, a {@link TransactionAbend} means the caller must back out the uncommitted unit of work.
 * The MQOPEN and MQGET/MQPUT/MQCLOSE connection handles are both the task default connection.
 */
@BusinessRule("BR-CODATE01-015")
public class Codate01 {

    static final String REPLY_QUEUE = "CARD.DEMO.REPLY.DATE";
    static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    static final long WAIT_MILLIS = 5000;
    static final int BUFFER_LENGTH = 1000;
    static final int QUEUE_NAME_LENGTH = 48;
    /** MQMI_NONE / MQCI_NONE: 24 binary zeros; the broker adapter generates an id on put. */
    static final byte[] MQMI_NONE = new byte[24];
    static final byte[] MQCI_NONE = new byte[24];
    /** Re-entries of 8000-TERMINATION after which the task is treated as a runaway (AICA). */
    static final int MAX_TERMINATION_DEPTH = 32;
    /** FORMATTIME MMDDYYYY DATESEP('-'). */
    static final DateTimeFormatter MMDDYYYY = DateTimeFormatter.ofPattern("MM-dd-uuuu");
    /** FORMATTIME TIME TIMESEP (default ':'), 24-hour, seconds truncated. */
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Logger LOG = LoggerFactory.getLogger(Codate01.class);

    /** The task ended abnormally; nothing since the last syncpoint may be committed. */
    public static class TransactionAbend extends RuntimeException {
        private final String abendCode;

        public TransactionAbend(String abendCode, String message) {
            super(abendCode + ": " + message);
            this.abendCode = abendCode;
        }

        public String abendCode() {
            return abendCode;
        }
    }

    /** EXEC CICS RETURN: unwinds the PERFORM stack to the end of the task. */
    private static final class CicsReturn extends RuntimeException {
        CicsReturn() {
            super(null, null, false, false);
        }
    }

    private final MessageQueues queues;
    private final Clock clock;
    private final Consumer<String> console;

    public Codate01(MessageQueues queues, Clock clock) {
        this(queues, clock, LOG::warn);
    }

    /** {@code console} receives the DISPLAY lines. */
    public Codate01(MessageQueues queues, Clock clock, Consumer<String> console) {
        this.queues = queues;
        this.clock = clock;
        this.console = console;
    }

    /** The trigger message named {@code triggerQueueName} as MQTM-QNAME. */
    @BusinessRule("BR-CODATE01-001")
    public void run(String triggerQueueName) {
        run(CicsTrigger.of(triggerQueueName));
    }

    @BusinessRule("BR-CODATE01-001")
    @BusinessRule("BR-CODATE01-013")
    public void run(CicsTrigger trigger) {
        try {
            new Task().control(trigger);
        } catch (CicsReturn end) {
            // normal end of task
        }
        queues.commit();
    }

    /** STRING 'SYSTEM DATE : ' WS-MMDDYYYY 'SYSTEM TIME : ' WS-TIME (46 characters). */
    @BusinessRule("BR-CODATE01-004")
    static String dateReply(LocalDateTime now) {
        return "SYSTEM DATE : " + MMDDYYYY.format(now) + "SYSTEM TIME : " + TIME.format(now);
    }

    /** Working storage of one task (PROGRAM IS INITIAL). */
    private final class Task {
        private final MqErrorRecord err = new MqErrorRecord();
        private final char[] mqBuffer = spaces(BUFFER_LENGTH);
        private String inputQueueName = Pic.x("", QUEUE_NAME_LENGTH);
        private String replyQueueName = Pic.x("", QUEUE_NAME_LENGTH);
        private String errorQueueName = Pic.x("", QUEUE_NAME_LENGTH);
        // Flag names as in the program: REPLY-QUEUE-OPEN marks the input queue, RESP-QUEUE-OPEN the reply queue.
        private boolean replyQueueOpen;
        private boolean respQueueOpen;
        private boolean errQueueOpen;
        private boolean noMoreMsgs;
        private byte[] mdMsgId = MQMI_NONE;
        private byte[] mdCorrelId = MQCI_NONE;
        private byte[] saveMsgId;
        private byte[] saveCorrelId;
        private long messageCount;
        private int terminationDepth;

        /** 1000-CONTROL. */
        @BusinessRule("BR-CODATE01-001")
        @BusinessRule("BR-CODATE01-002")
        @BusinessRule("BR-CODATE01-011")
        void control(CicsTrigger trigger) {
            openErrorQueue();
            if (trigger.normal()) {
                inputQueueName = Pic.x(trigger.queueName(), QUEUE_NAME_LENGTH);
                replyQueueName = Pic.x(REPLY_QUEUE, QUEUE_NAME_LENGTH);
            } else {
                err.errorPara("CICS RETRIEVE");
                String resp1D = Pic.nine(trigger.resp(), 8);
                // MOVE WS-CICS-RESP2-CD TO WS-CICS-RESP2-CD: the display copy keeps its VALUE ZERO.
                String resp2D = Pic.nine(0, 8);
                err.returnMessage("RESP: " + resp1D + resp2D + "END");
                error();
                terminate();
            }
            openInputQueue();
            openOutputQueue();
            getRequest();
            while (!noMoreMsgs) {
                mainProcess();
            }
            terminate();
        }

        /** 2300-OPEN-INPUT-QUEUE: INPUT-SHARED + SAVE-ALL-CONTEXT + FAIL-IF-QUIESCING. */
        @BusinessRule("BR-CODATE01-010")
        void openInputQueue() {
            Result r = queues.open(name(inputQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (r.ok()) {
                replyQueueOpen = true;
            } else {
                err.queueName(inputQueueName);
                err.returnMessage("INP MQOPEN ERR");
                error();
                terminate();
            }
        }

        /** 2400-OPEN-OUTPUT-QUEUE: OUTPUT + PASS-ALL-CONTEXT + FAIL-IF-QUIESCING. */
        @BusinessRule("BR-CODATE01-010")
        void openOutputQueue() {
            Result r = queues.open(name(replyQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (r.ok()) {
                respQueueOpen = true;
            } else {
                err.queueName(replyQueueName);
                err.returnMessage("OUT MQOPEN ERR");
                error();
                terminate();
            }
        }

        /** 2100-OPEN-ERROR-QUEUE: a failure can only go to the console. */
        @BusinessRule("BR-CODATE01-003")
        void openErrorQueue() {
            errorQueueName = Pic.x(ERROR_QUEUE, QUEUE_NAME_LENGTH);
            Result r = queues.open(name(errorQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (r.ok()) {
                errQueueOpen = true;
            } else {
                err.queueName(errorQueueName);
                err.returnMessage("ERR MQOPEN ERR");
                console.accept(err.render());
                terminate();
            }
        }

        /** 4000-MAIN-PROCESS: SYNCPOINT, then the next request. */
        @BusinessRule("BR-CODATE01-007")
        void mainProcess() {
            queues.commit();
            getRequest();
        }

        /** 3000-GET-REQUEST: GET with 5000 ms wait into the reused 1000-byte buffer. */
        @BusinessRule("BR-CODATE01-007")
        @BusinessRule("BR-CODATE01-008")
        @BusinessRule("BR-CODATE01-010")
        @BusinessRule("BR-CODATE01-014")
        void getRequest() {
            mdMsgId = MQMI_NONE;
            mdCorrelId = MQCI_NONE;
            GetResult g = queues.get(name(inputQueueName), WAIT_MILLIS, BUFFER_LENGTH);
            Result r = g.result();
            if (r.ok()) {
                Message m = g.message().orElseThrow();
                mdMsgId = m.msgId();
                mdCorrelId = m.correlId();
                err.conditionCode(r.completionCode());
                err.reasonCode(r.reasonCode());
                String body = m.body() == null ? "" : m.body();
                body.getChars(0, Math.min(body.length(), BUFFER_LENGTH), mqBuffer, 0);
                saveCorrelId = mdCorrelId;
                saveMsgId = mdMsgId;
                processRequestReply();
                messageCount++;
            } else if (r.reasonCode() == MessageQueues.MQRC_NO_MSG_AVAILABLE) {
                noMoreMsgs = true;
            } else {
                err.conditionCode(r.completionCode());
                err.reasonCode(r.reasonCode());
                err.queueName(inputQueueName);
                err.returnMessage("INP MQGET ERR:");
                error();
                terminate();
            }
        }

        /** 4000-PROCESS-REQUEST-REPLY: ASKTIME + FORMATTIME; the request content is never examined. */
        @BusinessRule("BR-CODATE01-004")
        @BusinessRule("BR-CODATE01-005")
        void processRequestReply() {
            putReply(dateReply(LocalDateTime.now(clock)));
        }

        /** 4100-PUT-REPLY: 1000 bytes, MsgId and CorrelId of the request, under syncpoint. */
        @BusinessRule("BR-CODATE01-002")
        @BusinessRule("BR-CODATE01-004")
        @BusinessRule("BR-CODATE01-006")
        @BusinessRule("BR-CODATE01-010")
        @BusinessRule("BR-CODATE01-013")
        void putReply(String replyText) {
            Pic.x(replyText, BUFFER_LENGTH).getChars(0, BUFFER_LENGTH, mqBuffer, 0);
            mdMsgId = saveMsgId;
            mdCorrelId = saveCorrelId;
            Result r = queues.put(name(replyQueueName), new Message(saveMsgId, saveCorrelId, new String(mqBuffer)));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(replyQueueName);
                err.returnMessage("MQPUT ERR");
                error();
                terminate();
            }
        }

        /** 9000-ERROR: MsgId/CorrelId are whatever the descriptor holds. */
        @BusinessRule("BR-CODATE01-009")
        @BusinessRule("BR-CODATE01-010")
        void error() {
            String errorMessage = Pic.x(err.render(), BUFFER_LENGTH);
            errorMessage.getChars(0, BUFFER_LENGTH, mqBuffer, 0);
            Result r = queues.put(name(errorQueueName), new Message(mdMsgId, mdCorrelId, errorMessage));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(errorQueueName);
                err.returnMessage("MQPUT ERR");
                console.accept(err.render());
                terminate();
            }
        }

        /** 8000-TERMINATION: open flags are never cleared, so a close failure re-closes everything. */
        @BusinessRule("BR-CODATE01-012")
        void terminate() {
            if (++terminationDepth > MAX_TERMINATION_DEPTH) {
                throw new TransactionAbend("AICA", "8000-TERMINATION re-entered " + MAX_TERMINATION_DEPTH + " times");
            }
            if (replyQueueOpen) {
                closeInputQueue();
            }
            if (respQueueOpen) {
                closeOutputQueue();
            }
            if (errQueueOpen) {
                closeErrorQueue();
            }
            throw new CicsReturn();
        }

        /** 5000-CLOSE-INPUT-QUEUE: a failure is recorded but not reported. */
        @BusinessRule("BR-CODATE01-012")
        void closeInputQueue() {
            Result r = queues.close(name(inputQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(inputQueueName);
                err.returnMessage("MQCLOSE ERR");
                terminate();
            }
        }

        /** 5100-CLOSE-OUTPUT-QUEUE: records the input queue name, not the reply queue. */
        @BusinessRule("BR-CODATE01-012")
        void closeOutputQueue() {
            Result r = queues.close(name(replyQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(inputQueueName);
                err.returnMessage("MQCLOSE ERR");
                terminate();
            }
        }

        /** 5200-CLOSE-ERROR-QUEUE: reports on the queue that failed to close. */
        @BusinessRule("BR-CODATE01-012")
        void closeErrorQueue() {
            Result r = queues.close(name(errorQueueName));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(errorQueueName);
                err.returnMessage("MQCLOSE ERR");
                error();
                terminate();
            }
        }
    }

    private static String name(String padded) {
        return padded.stripTrailing();
    }

    private static char[] spaces(int n) {
        char[] c = new char[n];
        Arrays.fill(c, ' ');
        return c;
    }
}
