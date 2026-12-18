package com.example.carddemo.poc.accountinquiry.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import java.time.Duration;

/**
 * The legacy literals as configuration: MOVE 'CARD.DEMO.REPLY.ACCT' TO REPLY-QUEUE-NAME (COACCT01.cbl:198),
 * MOVE 'CARD.DEMO.ERROR' TO ERROR-QUEUE-NAME (COACCT01.cbl:294) and MOVE 5000 TO MQGMO-WAITINTERVAL
 * (COACCT01.cbl:336). The request queue is not configured: it comes from the trigger.
 */
@BusinessRule({"BR-COACCT01-001", "BR-COACCT01-013"})
public record ServiceSettings(String replyQueue, String errorQueue, Duration waitInterval) {
}
