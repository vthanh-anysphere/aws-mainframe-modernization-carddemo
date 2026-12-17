package com.example.modernization.poc.common;

import java.util.Optional;

/**
 * Port for the IBM MQ calls the legacy programs make (MQOPEN/MQGET/MQPUT/MQCLOSE). The
 * production adapter is a broker client chosen at deployment; tests use {@link InMemoryMessageQueues}.
 * Completion and reason codes keep the MQI values so error records match the legacy layout.
 */
public interface MessageQueues {

    int MQCC_OK = 0;
    int MQCC_WARNING = 1;
    int MQCC_FAILED = 2;
    int MQRC_NONE = 0;
    int MQRC_NO_MSG_AVAILABLE = 2033;
    int MQRC_TRUNCATED_MSG_FAILED = 2080;
    int MQRC_UNKNOWN_OBJECT_NAME = 2085;

    record Message(byte[] msgId, byte[] correlId, String body) {}

    record Result(int completionCode, int reasonCode) {
        public static final Result OK = new Result(MQCC_OK, MQRC_NONE);

        public boolean ok() {
            return completionCode == MQCC_OK;
        }
    }

    record GetResult(Result result, Optional<Message> message) {}

    Result open(String queueName);

    /** MQGET with wait; {@code maxLength} mirrors the receive buffer length. */
    GetResult get(String queueName, long waitMillis, int maxLength);

    Result put(String queueName, Message message);

    Result close(String queueName);

    /** SYNCPOINT: commits gets and puts done since the last commit. */
    void commit();
}
