package com.example.modernization.poc.mq;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The paragraphs COACCT01 and CODATE01 share line for line (1000-CONTROL, 2100/2300/2400 opens,
 * 3000-GET-REQUEST, 4000-MAIN-PROCESS, 4100-PUT-REPLY, 9000-ERROR, 8000-TERMINATION and the
 * 5000/5100/5200 closes). Subclasses supply 4000-PROCESS-REQUEST-REPLY, the reply queue name and
 * the step name of the retrieve failure. Both programs are IS INITIAL: every {@link #run} starts
 * from fresh working storage.
 */
public abstract class MqRequestReplyProgram {
    static final int BUFFER_LENGTH = 1000;
    private static final Logger LOG = LoggerFactory.getLogger(MqRequestReplyProgram.class);

    protected final MessageQueue mq;
    protected final QueueNames queueNames;
    protected final MqSettings settings;

    protected MqRequestReplyProgram(MessageQueue mq, QueueNames queueNames, MqSettings settings) {
        this.mq = mq;
        this.queueNames = queueNames;
        this.settings = settings;
    }

    /** Value moved to REPLY-QUEUE-NAME after a successful retrieve. */
    abstract String replyQueue();

    /** Value moved to MQ-ERROR-PARA when the retrieve fails. */
    abstract String retrieveStepName();

    /** 4000-PROCESS-REQUEST-REPLY. */
    abstract void processRequestReply(Task task);

    /** Runs one task started by the trigger monitor; {@code trigger} is the RETRIEVE outcome. */
    @BusinessRule({"BR-COACCT01-013", "BR-CODATE01-009"})
    public RunResult run(CicsRetrieve trigger) {
        Task task = new Task();
        RunResult.Ending ending;
        try {
            task.control(trigger);
            throw new IllegalStateException("1000-CONTROL ends in 8000-TERMINATION");
        } catch (TaskReturn r) {
            // EXEC CICS RETURN: a normal task end commits the open unit of work.
            mq.commit();
            ending = RunResult.Ending.RETURN;
        } catch (RunawayTask r) {
            mq.backout();
            ending = RunResult.Ending.RUNAWAY_ABEND;
        } catch (RuntimeException e) {
            mq.backout();
            throw e;
        }
        return new RunResult(ending, List.copyOf(task.jobLog));
    }

    /** EXEC CICS RETURN reached from any paragraph: control never comes back to the caller. */
    private static final class TaskReturn extends RuntimeException {
        TaskReturn() {
            super(null, null, false, false);
        }
    }

    private static final class RunawayTask extends RuntimeException {
        RunawayTask() {
            super(null, null, false, false);
        }
    }

    /** Working storage and paragraphs of one task. */
    final class Task {
        // QUEUE-INFO
        private String inputQueueName = Cobol.pic("", 48);
        private String replyQueueName = Cobol.pic("", 48);
        private String errorQueueName = Cobol.pic("", 48);
        private int inputQueueHandle;
        private int outputQueueHandle;
        private int errorQueueHandle;

        // 88-levels; the input queue sets the flag named REPLY-QUEUE-OPEN, the reply queue RESP-QUEUE-OPEN.
        private boolean noMoreMsgs;
        private boolean replyQueueOpen;
        private boolean respQueueOpen;
        private boolean errQueueOpen;

        // MQ-ERR-DISPLAY after INITIALIZE: alphanumerics spaces, numerics zero.
        private String errorPara = Cobol.pic("", 25);
        private String applReturnMessage = Cobol.pic("", 25);
        private long applConditionCode;
        private long applReasonCode;
        private String applQueueName = Cobol.pic("", 48);

        /** MQ-BUFFER: no VALUE clause, assumed binary zeros; never cleared before a get. */
        private final char[] mqBuffer = new char[BUFFER_LENGTH];
        String requestMsgCopy = Cobol.pic("", BUFFER_LENGTH);
        String replyMessage = Cobol.pic("", BUFFER_LENGTH);
        private String saveMsgId;
        private String saveCorelId;
        @SuppressWarnings("unused")
        private String saveReply2q;
        @SuppressWarnings("unused")
        private long mqMsgCount;

        // MQ-MESSAGE-DESCRIPTOR: one MQMD shared by the get, the reply put and the error put.
        private String mdMsgId;
        private String mdCorrelId;
        private String mdReplyToQ;

        private int terminationEntries;
        private final List<String> jobLog = new ArrayList<>();

        Task() {
            Arrays.fill(mqBuffer, '\0');
        }

        /** 1000-CONTROL. */
        @BusinessRule({"BR-COACCT01-008", "BR-COACCT01-011", "BR-COACCT01-014", "BR-COACCT01-015",
                "BR-CODATE01-004", "BR-CODATE01-007", "BR-CODATE01-010", "BR-CODATE01-011"})
        void control(CicsRetrieve trigger) {
            openErrorQueue();
            if (trigger.normal()) {
                inputQueueName = Cobol.pic(trigger.triggerQueueName(), 48);
                replyQueueName = Cobol.pic(replyQueue(), 48);
            } else {
                errorPara = Cobol.pic(retrieveStepName(), 25);
                long resp1Display = Math.abs((long) trigger.resp()) % 100_000_000L;
                // MOVE WS-CICS-RESP2-CD TO WS-CICS-RESP2-CD: the displayed RESP2 stays zero.
                long resp2Display = 0;
                applReturnMessage = Cobol.stringInto(applReturnMessage,
                        "RESP: " + String.format("%08d%08d", resp1Display, resp2Display) + "END");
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

        /** 2300-OPEN-INPUT-QUEUE. */
        @BusinessRule({"BR-COACCT01-015", "BR-CODATE01-011"})
        void openInputQueue() {
            MessageQueue.Opened o = mq.open(inputQueueName.stripTrailing(), MessageQueue.OpenIntent.INPUT_SHARED);
            setCodes(o.status());
            if (o.status().isOk()) {
                inputQueueHandle = o.handle();
                replyQueueOpen = true;
            } else {
                applQueueName = inputQueueName;
                applReturnMessage = Cobol.pic("INP MQOPEN ERR", 25);
                error();
                terminate();
            }
        }

        /** 2400-OPEN-OUTPUT-QUEUE. */
        @BusinessRule({"BR-COACCT01-008", "BR-COACCT01-015", "BR-CODATE01-004", "BR-CODATE01-011"})
        void openOutputQueue() {
            MessageQueue.Opened o = mq.open(replyQueueName.stripTrailing(), MessageQueue.OpenIntent.OUTPUT);
            setCodes(o.status());
            if (o.status().isOk()) {
                outputQueueHandle = o.handle();
                respQueueOpen = true;
            } else {
                applQueueName = replyQueueName;
                applReturnMessage = Cobol.pic("OUT MQOPEN ERR", 25);
                error();
                terminate();
            }
        }

        /** 2100-OPEN-ERROR-QUEUE. */
        @BusinessRule({"BR-COACCT01-008", "BR-COACCT01-015", "BR-CODATE01-004", "BR-CODATE01-011"})
        void openErrorQueue() {
            errorQueueName = Cobol.pic(queueNames.error(), 48);
            MessageQueue.Opened o = mq.open(errorQueueName.stripTrailing(), MessageQueue.OpenIntent.OUTPUT);
            setCodes(o.status());
            if (o.status().isOk()) {
                errorQueueHandle = o.handle();
                errQueueOpen = true;
            } else {
                applQueueName = errorQueueName;
                applReturnMessage = Cobol.pic("ERR MQOPEN ERR", 25);
                display(errDisplay());
                terminate();
            }
        }

        /** 4000-MAIN-PROCESS: commit, then the next get. */
        @BusinessRule({"BR-COACCT01-011", "BR-COACCT01-013", "BR-CODATE01-007", "BR-CODATE01-009"})
        void mainProcess() {
            mq.commit();
            getRequest();
        }

        /** 3000-GET-REQUEST. */
        @BusinessRule({"BR-COACCT01-001", "BR-COACCT01-009", "BR-COACCT01-011", "BR-COACCT01-012",
                "BR-COACCT01-020", "BR-CODATE01-001", "BR-CODATE01-005", "BR-CODATE01-007",
                "BR-CODATE01-008", "BR-CODATE01-016"})
        void getRequest() {
            mdMsgId = null;
            mdCorrelId = null;
            requestMsgCopy = Cobol.pic("", 4) + "0".repeat(11) + Cobol.pic("", 985);
            MessageQueue.Got got = mq.get(inputQueueHandle, settings.waitIntervalMs(), BUFFER_LENGTH);
            MqStatus s = got.status();
            if (s.isOk()) {
                MqMessage m = got.message();
                mdMsgId = m.messageId();
                mdCorrelId = m.correlationId();
                mdReplyToQ = m.replyToQueue();
                setCodes(s);
                // MQGET fills only the received length; the rest of MQ-BUFFER keeps earlier content.
                String data = m.payload();
                data.getChars(0, Math.min(data.length(), BUFFER_LENGTH), mqBuffer, 0);
                String requestMessage = new String(mqBuffer);
                saveCorelId = mdCorrelId;
                saveReply2q = mdReplyToQ;
                saveMsgId = mdMsgId;
                requestMsgCopy = requestMessage;
                processRequestReply(this);
                mqMsgCount++;
            } else if (s.completion() == MqStatus.Completion.NO_MESSAGE_AVAILABLE) {
                noMoreMsgs = true;
            } else {
                setCodes(s);
                applQueueName = inputQueueName;
                applReturnMessage = Cobol.pic("INP MQGET ERR:", 25);
                error();
                terminate();
            }
        }

        /** 4100-PUT-REPLY: to the fixed reply queue, with the request's message and correlation ids. */
        @BusinessRule({"BR-COACCT01-009", "BR-COACCT01-010", "BR-COACCT01-017",
                "BR-CODATE01-005", "BR-CODATE01-006", "BR-CODATE01-013"})
        void putReply() {
            replyMessage.getChars(0, BUFFER_LENGTH, mqBuffer, 0);
            mdMsgId = saveMsgId;
            mdCorrelId = saveCorelId;
            MqStatus s = mq.put(outputQueueHandle,
                    MqMessage.text(new String(mqBuffer), mdMsgId, mdCorrelId, mdReplyToQ));
            setCodes(s);
            if (!s.isOk()) {
                applQueueName = replyQueueName;
                applReturnMessage = Cobol.pic("MQPUT ERR", 25);
                error();
                terminate();
            }
        }

        /** 9000-ERROR: MQ-ERR-DISPLAY padded to 1000 onto the error queue. */
        @BusinessRule({"BR-COACCT01-016", "BR-CODATE01-012"})
        void error() {
            String errorMessage = Cobol.pic(errDisplay(), BUFFER_LENGTH);
            errorMessage.getChars(0, BUFFER_LENGTH, mqBuffer, 0);
            MqStatus s = mq.put(errorQueueHandle,
                    MqMessage.text(new String(mqBuffer), mdMsgId, mdCorrelId, mdReplyToQ));
            setCodes(s);
            if (!s.isOk()) {
                applQueueName = errorQueueName;
                applReturnMessage = Cobol.pic("MQPUT ERR", 25);
                display(errDisplay());
                terminate();
            }
        }

        /**
         * 8000-TERMINATION. The open flags are never reset and a close failure performs this
         * paragraph again, so a failing close is retried from the top; past the runaway limit
         * the task abends.
         */
        @BusinessRule({"BR-COACCT01-018", "BR-CODATE01-014"})
        void terminate() {
            if (++terminationEntries > settings.runawayTerminationLimit()) {
                throw new RunawayTask();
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
            throw new TaskReturn();
        }

        /** 5000-CLOSE-INPUT-QUEUE. */
        @BusinessRule({"BR-COACCT01-018", "BR-CODATE01-014"})
        void closeInputQueue() {
            MqStatus s = mq.close(inputQueueHandle);
            setCodes(s);
            if (!s.isOk()) {
                applQueueName = inputQueueName;
                applReturnMessage = Cobol.pic("MQCLOSE ERR", 25);
                terminate();
            }
        }

        /** 5100-CLOSE-OUTPUT-QUEUE: reports the input queue name, as the legacy does. */
        @BusinessRule({"BR-COACCT01-018", "BR-CODATE01-014"})
        void closeOutputQueue() {
            MqStatus s = mq.close(outputQueueHandle);
            setCodes(s);
            if (!s.isOk()) {
                applQueueName = inputQueueName;
                applReturnMessage = Cobol.pic("MQCLOSE ERR", 25);
                terminate();
            }
        }

        /** 5200-CLOSE-ERROR-QUEUE. */
        @BusinessRule({"BR-COACCT01-018", "BR-CODATE01-014"})
        void closeErrorQueue() {
            MqStatus s = mq.close(errorQueueHandle);
            setCodes(s);
            if (!s.isOk()) {
                applQueueName = errorQueueName;
                applReturnMessage = Cobol.pic("MQCLOSE ERR", 25);
                error();
                terminate();
            }
        }

        /** Error path of a non-MQ step (the account file read): codes, queue name, text, 9000, 8000. */
        void fail(long conditionCode, long reasonCode, String message) {
            applConditionCode = conditionCode;
            applReasonCode = reasonCode;
            applQueueName = inputQueueName;
            applReturnMessage = Cobol.pic(message, 25);
            error();
            terminate();
        }

        private void setCodes(MqStatus s) {
            applConditionCode = s.conditionCode();
            applReasonCode = s.reasonCode();
        }

        /** MQ-ERR-DISPLAY: S9(9) codes moved to 9(2) and 9(5) keep the low-order digits, no sign. */
        @BusinessRule({"BR-COACCT01-016", "BR-CODATE01-012"})
        String errDisplay() {
            return errorPara + "  " + applReturnMessage + "  "
                    + String.format("%02d", Math.abs(applConditionCode) % 100) + "  "
                    + String.format("%05d", Math.abs(applReasonCode) % 100_000) + "  "
                    + applQueueName;
        }

        private void display(String line) {
            jobLog.add(line);
            LOG.warn("{}", line);
        }
    }
}
