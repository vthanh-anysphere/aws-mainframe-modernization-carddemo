package com.carddemo.modernization.accountinquiry.application;

import java.util.Optional;

/**
 * Result of one MQGET. {@code noMessageAvailable} is the adapter's answer to "is the reason code
 * MQRC-NO-MSG-AVAILABLE", which the legacy tests whatever the completion code (COACCT01.cbl:377).
 */
public record AcctInquiryReceipt(AcctInquiryMqStatus status, boolean noMessageAvailable, Optional<AcctInquiryInbound> message) {

    public AcctInquiryReceipt {
        if (status.completedOk() && message.isEmpty()) {
            throw new IllegalArgumentException("a completed read carries a message");
        }
    }

    public static AcctInquiryReceipt received(AcctInquiryMqStatus status, AcctInquiryInbound message) {
        return new AcctInquiryReceipt(status, false, Optional.of(message));
    }

    public static AcctInquiryReceipt noMessage(AcctInquiryMqStatus status) {
        return new AcctInquiryReceipt(status, true, Optional.empty());
    }

    public static AcctInquiryReceipt failed(AcctInquiryMqStatus status) {
        return new AcctInquiryReceipt(status, false, Optional.empty());
    }
}
