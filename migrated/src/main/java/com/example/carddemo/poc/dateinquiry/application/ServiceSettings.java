package com.example.carddemo.poc.dateinquiry.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import java.time.Duration;

/**
 * The legacy literals as configuration: MOVE 'CARD.DEMO.REPLY.DATE' TO REPLY-QUEUE-NAME (CODATE01.cbl:147),
 * MOVE 'CARD.DEMO.ERROR' TO ERROR-QUEUE-NAME (CODATE01.cbl:243), MOVE 5000 TO MQGMO-WAITINTERVAL
 * (CODATE01.cbl:285). TIMESEP has no value in the source (CODATE01.cbl:352), so the CICS default separator is a
 * setting until the SME confirms it (open question). The request queue comes from the trigger.
 */
@BusinessRule({"BR-CODATE01-001", "BR-CODATE01-005", "BR-CODATE01-009"})
public record ServiceSettings(String replyQueue, String errorQueue, Duration waitInterval, String timeSeparator) {

    public ServiceSettings {
        if (timeSeparator == null || timeSeparator.length() != 1) {
            throw new IllegalArgumentException("TIMESEP is one character");
        }
    }
}
