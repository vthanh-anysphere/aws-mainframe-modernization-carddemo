package com.carddemo.modernization.dateinquiry.application;

/**
 * The outcome of the trigger read. {@code normal} is RESP = DFHRESP(NORMAL); {@code response} and
 * {@code response2} are RESP and RESP2 as the runtime reports them (no CICS values are assumed here).
 *
 * @param queueName MQTM-QNAME, the request queue
 */
public record DateInquiryTriggerData(boolean normal, String queueName, long response, long response2) {

    public static DateInquiryTriggerData normal(String queueName) {
        return new DateInquiryTriggerData(true, queueName, 0, 0);
    }

    public static DateInquiryTriggerData failed(long response, long response2) {
        return new DateInquiryTriggerData(false, "", response, response2);
    }
}
