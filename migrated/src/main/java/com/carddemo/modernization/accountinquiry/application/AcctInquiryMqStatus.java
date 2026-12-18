package com.carddemo.modernization.accountinquiry.application;

/**
 * What one queue operation returned: whether it completed with MQCC-OK, and the completion and reason codes the
 * transport reported. The values are the transport's own; this slice never invents MQ codes (OQ-6-3).
 */
public record AcctInquiryMqStatus(boolean completedOk, long conditionCode, long reasonCode) {

    public static AcctInquiryMqStatus ok(long conditionCode, long reasonCode) {
        return new AcctInquiryMqStatus(true, conditionCode, reasonCode);
    }

    public static AcctInquiryMqStatus failed(long conditionCode, long reasonCode) {
        return new AcctInquiryMqStatus(false, conditionCode, reasonCode);
    }
}
