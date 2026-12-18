package com.carddemo.modernization.accountinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * MQ-BUFFER PIC X(1000) (COACCT01.cbl:50). It is never cleared: MQGET lays the received bytes over it and leaves the
 * rest as it was, 4100-PUT-REPLY and 9000-ERROR move the outgoing message into it (COACCT01.cbl:467,505), and the
 * whole 1,000 bytes are copied to the request area after every successful read, whatever the received length
 * (COACCT01.cbl:369,373).
 */
public record AcctInquiryReceiveBuffer(String content) {

    public AcctInquiryReceiveBuffer {
        if (content == null || content.length() != AcctInquiryMessageArea.LENGTH) {
            throw new IllegalArgumentException("MQ-BUFFER is " + AcctInquiryMessageArea.LENGTH + " characters");
        }
    }

    /**
     * MQ-BUFFER has no VALUE clause, so its first contents are not defined by the program; the migrated run starts
     * from spaces (OQ-6-2-AcctInquiry).
     */
    public static AcctInquiryReceiveBuffer initial() {
        return new AcctInquiryReceiveBuffer(" ".repeat(AcctInquiryMessageArea.LENGTH));
    }

    /** MQGET into the 1,000-byte buffer: the received bytes replace the start of the buffer only. */
    @BusinessRule({"BR-COACCT01-009", "BR-COACCT01-018"})
    public AcctInquiryReceiveBuffer receive(String payload) {
        String written = payload.length() > AcctInquiryMessageArea.LENGTH ? payload.substring(0, AcctInquiryMessageArea.LENGTH) : payload;
        return new AcctInquiryReceiveBuffer(written + content.substring(written.length()));
    }

    /** MOVE REPLY-MESSAGE / ERROR-MESSAGE TO MQ-BUFFER before the MQPUT. */
    @BusinessRule("BR-COACCT01-009")
    public AcctInquiryReceiveBuffer hold(String message) {
        return new AcctInquiryReceiveBuffer(AcctInquiryMessageArea.fill(message));
    }
}
