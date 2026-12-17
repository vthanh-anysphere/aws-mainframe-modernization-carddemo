package com.example.modernization.poc.coacct01;

import com.example.modernization.poc.common.MessageQueues;
import com.example.modernization.poc.common.MessageQueues.GetResult;
import com.example.modernization.poc.common.MessageQueues.Message;
import com.example.modernization.poc.common.MessageQueues.Result;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.account.AccountRepository;
import com.example.modernization.shared.cobol.Pic;
import com.example.modernization.shared.record.AccountRecord;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * COACCT01 (app/app-vsam-mq/cbl/COACCT01.cbl), transaction CDRA: MQ-triggered account inquiry. Drains
 * the triggering queue one request at a time, replies on CARD.DEMO.REPLY.ACCT and reports failures on
 * CARD.DEMO.ERROR. One call of {@link #run} is one CICS task; a normal end commits, a
 * {@link TransactionAbend} means the caller must back out the uncommitted unit of work.
 */
public class Coacct01 {

    static final String REPLY_QUEUE = "CARD.DEMO.REPLY.ACCT";
    static final String ERROR_QUEUE = "CARD.DEMO.ERROR";
    static final long WAIT_MILLIS = 5000;
    static final int BUFFER_LENGTH = 1000;
    static final int QUEUE_NAME_LENGTH = 48;
    static final int DFHRESP_NORMAL = 0;
    static final int DFHRESP_NOTFND = 13;
    static final int DFHRESP_IOERR = 17;
    /** MQMI_NONE / MQCI_NONE: 24 binary zeros; the broker adapter generates an id on put. */
    static final byte[] MQMI_NONE = new byte[24];
    static final byte[] MQCI_NONE = new byte[24];
    /** Re-entries of 8000-TERMINATION after which the task is treated as a runaway (AICA). */
    static final int MAX_TERMINATION_DEPTH = 32;

    private static final Logger LOG = LoggerFactory.getLogger(Coacct01.class);
    private static final Charset EBCDIC = Charset.forName("IBM037");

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
    private final AccountRepository accounts;
    private final Consumer<String> jobLog;

    public Coacct01(MessageQueues queues, AccountRepository accounts) {
        this(queues, accounts, LOG::warn);
    }

    /** {@code jobLog} receives the DISPLAY lines (the CICS job log). */
    public Coacct01(MessageQueues queues, AccountRepository accounts, Consumer<String> jobLog) {
        this.queues = queues;
        this.accounts = accounts;
        this.jobLog = jobLog;
    }

    /** The trigger message named {@code triggerQueueName} as MQTM-QNAME. */
    @BusinessRule("BR-COACCT01-001")
    public void run(String triggerQueueName) {
        run(CicsTrigger.of(triggerQueueName));
    }

    @BusinessRule("BR-COACCT01-001")
    @BusinessRule("BR-COACCT01-021")
    public void run(CicsTrigger trigger) {
        try {
            new Task().control(trigger);
        } catch (CicsReturn end) {
            // normal end of task
        }
        queues.commit();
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
        @BusinessRule("BR-COACCT01-001")
        @BusinessRule("BR-COACCT01-002")
        @BusinessRule("BR-COACCT01-003")
        void control(CicsTrigger trigger) {
            openErrorQueue();
            if (trigger.normal()) {
                inputQueueName = Pic.x(trigger.queueName(), QUEUE_NAME_LENGTH);
                replyQueueName = Pic.x(REPLY_QUEUE, QUEUE_NAME_LENGTH);
            } else {
                err.errorPara("CICS RETREIVE");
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
        @BusinessRule("BR-COACCT01-005")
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
        @BusinessRule("BR-COACCT01-005")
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

        /** 2100-OPEN-ERROR-QUEUE: a failure can only go to the job log. */
        @BusinessRule("BR-COACCT01-004")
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
                jobLog.accept(err.render());
                terminate();
            }
        }

        /** 4000-MAIN-PROCESS: SYNCPOINT, then the next request. */
        @BusinessRule("BR-COACCT01-021")
        void mainProcess() {
            queues.commit();
            getRequest();
        }

        /**
         * 3000-GET-REQUEST: GET with 5000 ms wait into the 1000-byte buffer, which is neither cleared
         * nor trimmed to the received length, so a short message keeps the tail of the previous reply.
         */
        @BusinessRule("BR-COACCT01-006")
        @BusinessRule("BR-COACCT01-008")
        @BusinessRule("BR-COACCT01-020")
        @BusinessRule("BR-COACCT01-023")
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
                processRequestReply(new String(mqBuffer));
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

        /** 4000-PROCESS-REQUEST-REPLY: WS-FUNC = positions 1-4, WS-KEY = positions 5-15. */
        @BusinessRule("BR-COACCT01-007")
        @BusinessRule("BR-COACCT01-009")
        @BusinessRule("BR-COACCT01-010")
        @BusinessRule("BR-COACCT01-011")
        @BusinessRule("BR-COACCT01-014")
        @BusinessRule("BR-COACCT01-015")
        void processRequestReply(String request) {
            String func = request.substring(0, 4);
            String key = request.substring(4, 15);
            if (func.equals("INQA") && zonedValue(key) > 0) {
                int resp;
                int resp2 = 0;
                Optional<AccountRecord> account = Optional.empty();
                if (key.chars().allMatch(c -> c >= '0' && c <= '9')) {
                    try {
                        account = accounts.findById(Long.parseLong(key));
                        resp = account.isPresent() ? DFHRESP_NORMAL : DFHRESP_NOTFND;
                    } catch (RuntimeException e) {
                        LOG.debug("ACCTDAT read failed", e);
                        resp = DFHRESP_IOERR;
                    }
                } else {
                    resp = DFHRESP_NOTFND;
                }
                if (resp == DFHRESP_NORMAL) {
                    putReply(accountResponse(account.orElseThrow()));
                } else if (resp == DFHRESP_NOTFND) {
                    putReply("INVALID REQUEST PARAMETERS " + "ACCT ID : " + key);
                } else {
                    err.conditionCode(resp);
                    err.reasonCode(resp2);
                    err.queueName(inputQueueName);
                    err.returnMessage("ERROR WHILE READING ACCTFILE");
                    error();
                    terminate();
                }
            } else {
                putReply("INVALID REQUEST PARAMETERS " + "ACCT ID : " + key + "FUNCTION : " + func);
            }
        }

        /** 4100-PUT-REPLY: 1000 bytes, MsgId and CorrelId of the request, under syncpoint. */
        @BusinessRule("BR-COACCT01-003")
        @BusinessRule("BR-COACCT01-016")
        @BusinessRule("BR-COACCT01-017")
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
        @BusinessRule("BR-COACCT01-018")
        @BusinessRule("BR-COACCT01-019")
        void error() {
            String errorMessage = Pic.x(err.render(), BUFFER_LENGTH);
            errorMessage.getChars(0, BUFFER_LENGTH, mqBuffer, 0);
            Result r = queues.put(name(errorQueueName), new Message(mdMsgId, mdCorrelId, errorMessage));
            err.conditionCode(r.completionCode());
            err.reasonCode(r.reasonCode());
            if (!r.ok()) {
                err.queueName(errorQueueName);
                err.returnMessage("MQPUT ERR");
                jobLog.accept(err.render());
                terminate();
            }
        }

        /** 8000-TERMINATION: open flags are never cleared, so a close failure re-closes everything. */
        @BusinessRule("BR-COACCT01-022")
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
        @BusinessRule("BR-COACCT01-022")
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
        @BusinessRule("BR-COACCT01-022")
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
        @BusinessRule("BR-COACCT01-022")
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

    /** WS-ACCT-RESPONSE (COACCT01.cbl:130-169), 252 bytes; amounts are copied as stored (zoned, overpunch). */
    @BusinessRule("BR-COACCT01-012")
    @BusinessRule("BR-COACCT01-013")
    static String accountResponse(AccountRecord a) {
        return "ACCOUNT ID : " + Pic.nine(a.acctId(), 11)
                + "ACCOUNT STATUS : " + Pic.x(a.acctActiveStatus(), 1)
                + "BALANCE : " + zoned(a.acctCurrBal())
                + "CREDIT LIMIT : " + zoned(a.acctCreditLimit())
                + "CASH LIMIT : " + zoned(a.acctCashCreditLimit())
                + "OPEN DATE : " + Pic.x(a.acctOpenDate(), 10)
                + "EXPR DATE : " + Pic.x(a.acctExpirationDate(), 10)
                + "REIS DATE : " + Pic.x(a.acctReissueDate(), 10)
                + "CREDIT BAL : " + zoned(a.acctCurrCycCredit())
                + "DEBIT BAL : " + zoned(a.acctCurrCycDebit())
                + "GROUP ID : " + Pic.x(a.acctGroupId(), 10);
    }

    private static String zoned(BigDecimal v) {
        return Pic.encodeSignedZoned(v, 12, 2);
    }

    /**
     * WS-KEY PIC 9(11) compared with ZEROES without a NUMERIC test: the value is taken from the digit
     * nibble of each character's EBCDIC code (as PACK does); a nibble above 9 is a data exception (ASRA).
     */
    @BusinessRule("BR-COACCT01-009")
    static long zonedValue(String key) {
        long value = 0;
        for (byte b : key.getBytes(EBCDIC)) {
            int nibble = b & 0x0F;
            if (nibble > 9) {
                throw new TransactionAbend("ASRA", "data exception in WS-KEY '" + key + "'");
            }
            value = value * 10 + nibble;
        }
        return value;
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
