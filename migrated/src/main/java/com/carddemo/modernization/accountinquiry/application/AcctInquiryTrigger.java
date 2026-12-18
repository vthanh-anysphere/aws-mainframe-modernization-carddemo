package com.carddemo.modernization.accountinquiry.application;

import java.util.Optional;

/**
 * Result of EXEC CICS RETRIEVE INTO(MQTM) (COACCT01.cbl:191-196): the request queue name MQTM-QNAME when the
 * response was NORMAL, otherwise the RESP and RESP2 values the CICS facade reported.
 */
public record AcctInquiryTrigger(Optional<String> requestQueueName, long resp, long resp2) {

    public static AcctInquiryTrigger retrieved(String requestQueueName) {
        return new AcctInquiryTrigger(Optional.of(requestQueueName), 0, 0);
    }

    public static AcctInquiryTrigger notRetrieved(long resp, long resp2) {
        return new AcctInquiryTrigger(Optional.empty(), resp, resp2);
    }
}
