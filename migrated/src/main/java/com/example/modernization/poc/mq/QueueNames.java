package com.example.modernization.poc.mq;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Fixed queue names of COACCT01 / CODATE01, now configuration with the legacy values as defaults.
 * The input queue is not here: it comes from the trigger message (MQTM-QNAME) as in the legacy code.
 */
@ConfigurationProperties("carddemo.mq.queues")
public record QueueNames(
        @DefaultValue("CARD.DEMO.REPLY.ACCT") String accountReply,
        @DefaultValue("CARD.DEMO.REPLY.DATE") String dateReply,
        @DefaultValue("CARD.DEMO.ERROR") String error) {

    public static QueueNames legacy() {
        return new QueueNames("CARD.DEMO.REPLY.ACCT", "CARD.DEMO.REPLY.DATE", "CARD.DEMO.ERROR");
    }
}
