package com.carddemo.modernization.dateinquiry.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The values CODATE01 hardcodes, as configuration with the legacy values. The request queue is not here: it comes
 * from the trigger message (BR-CODATE01-001).
 *
 * @param replyQueue    REPLY-QUEUE-NAME, 'CARD.DEMO.REPLY.DATE' (CODATE01.cbl:147)
 * @param errorQueue    ERROR-QUEUE-NAME, 'CARD.DEMO.ERROR' (CODATE01.cbl:243)
 * @param waitMillis    MQGMO-WAITINTERVAL, 5000 ms (CODATE01.cbl:285-286)
 * @param timeSeparator the CICS default FORMATTIME time separator (CODATE01.cbl:351-352); not stated in the export
 */
@BusinessRule({"BR-CODATE01-003", "BR-CODATE01-004", "BR-CODATE01-007"})
public record DateInquirySettings(String replyQueue, String errorQueue, long waitMillis, char timeSeparator) {

    public static final String LEGACY_REPLY_QUEUE = "CARD.DEMO.REPLY.DATE";
    public static final String LEGACY_ERROR_QUEUE = "CARD.DEMO.ERROR";
    public static final long LEGACY_WAIT_MILLIS = 5000;

    public DateInquirySettings {
        if (replyQueue == null || replyQueue.isBlank() || errorQueue == null || errorQueue.isBlank()) {
            throw new IllegalArgumentException("reply and error queue names are required");
        }
        if (waitMillis < 0) {
            throw new IllegalArgumentException("wait interval must not be negative: " + waitMillis);
        }
    }

    /** The legacy queue names and wait interval; the time separator must be confirmed (open question). */
    public static DateInquirySettings legacy(char timeSeparator) {
        return new DateInquirySettings(LEGACY_REPLY_QUEUE, LEGACY_ERROR_QUEUE, LEGACY_WAIT_MILLIS, timeSeparator);
    }
}
