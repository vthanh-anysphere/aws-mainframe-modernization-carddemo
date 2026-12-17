package com.example.modernization.poc.mq;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Values the legacy programs hard-code or leave to the platform.
 *
 * @param waitIntervalMs MQGMO-WAITINTERVAL, 5000 in both programs
 * @param timeSeparator FORMATTIME TIMESEP without a value: the character is not in the code
 *     (open question on BR-CODATE01-002); ':' is an assumption
 * @param runawayTerminationLimit entries into 8000-TERMINATION after which the task is treated as
 *     a CICS runaway task and abended; the legacy restarts termination after every close failure
 *     with no limit (BR-COACCT01-018, BR-CODATE01-014)
 * @param accountFileErrorResp RESP reported when the account read fails for a reason other than
 *     not found; a database error has no CICS RESP, so the value is configuration
 * @param accountFileErrorResp2 RESP2 for the same case
 */
@ConfigurationProperties("carddemo.mq")
public record MqSettings(
        @DefaultValue("5000") long waitIntervalMs,
        @DefaultValue(":") String timeSeparator,
        @DefaultValue("100") int runawayTerminationLimit,
        @DefaultValue("0") int accountFileErrorResp,
        @DefaultValue("0") int accountFileErrorResp2) {

    public static MqSettings legacy() {
        return new MqSettings(5000, ":", 100, 0, 0);
    }
}
