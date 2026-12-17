package com.example.modernization.poc.mq;

/**
 * Outcome of one MQ call: the MQ-CONDITION-CODE / MQ-REASON-CODE pair as returned by the queue
 * manager, plus the classification the legacy code makes with constants from CMQV (MQCC-OK,
 * MQRC-NO-MSG-AVAILABLE). CMQV is not in the export, so the adapter classifies the call and
 * supplies the raw numbers; the programs never compare numbers themselves.
 */
public record MqStatus(Completion completion, int conditionCode, int reasonCode) {

    public enum Completion {
        /** Condition code equals MQCC-OK. */
        OK,
        /** Condition code is not MQCC-OK and reason code equals MQRC-NO-MSG-AVAILABLE. */
        NO_MESSAGE_AVAILABLE,
        /** Any other outcome. */
        FAILED
    }

    public static MqStatus ok(int conditionCode, int reasonCode) {
        return new MqStatus(Completion.OK, conditionCode, reasonCode);
    }

    public static MqStatus noMessage(int conditionCode, int reasonCode) {
        return new MqStatus(Completion.NO_MESSAGE_AVAILABLE, conditionCode, reasonCode);
    }

    public static MqStatus failed(int conditionCode, int reasonCode) {
        return new MqStatus(Completion.FAILED, conditionCode, reasonCode);
    }

    public boolean isOk() {
        return completion == Completion.OK;
    }
}
