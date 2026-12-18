package com.carddemo.modernization.accountinquiry.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The WORKING-STORAGE constants of COACCT01 as configuration, with the legacy values in {@link #legacy()}.
 * {@code terminationRestartLimit} bounds the shutdown restarts of BR-COACCT01-020, which the legacy repeats without
 * a limit (OQ-6-4-AcctInquiry).
 */
public record AcctInquirySettings(String replyQueueName, String errorQueueName, int waitIntervalMillis, int terminationRestartLimit) {

    /** COACCT01.cbl:198. */
    public static final String LEGACY_REPLY_QUEUE = "CARD.DEMO.REPLY.ACCT";
    /** COACCT01.cbl:294. */
    public static final String LEGACY_ERROR_QUEUE = "CARD.DEMO.ERROR";
    /** MQGMO-WAITINTERVAL, COACCT01.cbl:337. */
    public static final int LEGACY_WAIT_INTERVAL_MILLIS = 5000;

    public AcctInquirySettings {
        if (replyQueueName == null || replyQueueName.isBlank() || errorQueueName == null || errorQueueName.isBlank()) {
            throw new IllegalArgumentException("reply and error queue names are required");
        }
        if (waitIntervalMillis < 0 || terminationRestartLimit < 0) {
            throw new IllegalArgumentException("wait interval and restart limit are not negative");
        }
    }

    @BusinessRule({"BR-COACCT01-003", "BR-COACCT01-004", "BR-COACCT01-007"})
    public static AcctInquirySettings legacy() {
        return new AcctInquirySettings(LEGACY_REPLY_QUEUE, LEGACY_ERROR_QUEUE, LEGACY_WAIT_INTERVAL_MILLIS, 100);
    }
}
