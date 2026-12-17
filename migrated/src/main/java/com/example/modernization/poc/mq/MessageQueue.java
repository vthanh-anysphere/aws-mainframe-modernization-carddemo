package com.example.modernization.poc.mq;

/**
 * Port for the IBM MQ calls made by COACCT01 and CODATE01 (MQOPEN, MQGET, MQPUT, MQCLOSE) and for
 * the CICS unit of work they run in (EXEC CICS SYNCPOINT and task-end backout).
 *
 * <p>Every get and put runs under syncpoint (MQGMO-SYNCPOINT, MQPMO-SYNCPOINT): a got message
 * stays reserved and a put message stays invisible until {@link #commit()}; {@link #backout()}
 * returns got messages to their queue and discards puts. The queue manager is the default one
 * (QMGR-NAME and MQOD-OBJECTQMGRNAME are spaces), so it is not a parameter.
 */
public interface MessageQueue {

    /** MQOPEN options used by the programs; the option values are in the missing CMQV. */
    enum OpenIntent {
        /** MQOO-INPUT-SHARED + MQOO-SAVE-ALL-CONTEXT + MQOO-FAIL-IF-QUIESCING. */
        INPUT_SHARED,
        /** MQOO-OUTPUT + MQOO-PASS-ALL-CONTEXT + MQOO-FAIL-IF-QUIESCING. */
        OUTPUT
    }

    record Opened(MqStatus status, int handle) {}

    record Got(MqStatus status, MqMessage message) {}

    /** MQOPEN of {@code queueName} (MQOD-OBJECTNAME without its trailing blanks). */
    Opened open(String queueName, OpenIntent intent);

    /**
     * MQGET with MQGMO-SYNCPOINT + MQGMO-FAIL-IF-QUIESCING + MQGMO-CONVERT + MQGMO-WAIT, any message
     * id and correlation id (MQMI-NONE / MQCI-NONE), waiting at most {@code waitMillis}
     * (MQGMO-WAITINTERVAL) into a receive area of {@code bufferLength} characters.
     */
    Got get(int handle, long waitMillis, int bufferLength);

    /** MQPUT with MQPMO-SYNCPOINT + MQPMO-DEFAULT-CONTEXT + MQPMO-FAIL-IF-QUIESCING, CCSID MQCCSI-Q-MGR. */
    MqStatus put(int handle, MqMessage message);

    /** MQCLOSE with MQCO-NONE. */
    MqStatus close(int handle);

    /** EXEC CICS SYNCPOINT (and the implicit syncpoint of a normal task end). */
    void commit();

    /** Unit-of-work backout, as CICS does when the task abends. */
    void backout();
}
