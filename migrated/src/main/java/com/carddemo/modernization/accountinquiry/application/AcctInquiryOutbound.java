package com.carddemo.modernization.accountinquiry.application;

import com.carddemo.modernization.accountinquiry.domain.AcctInquiryMessageArea;
import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * One message put by COACCT01: always the whole 1,000-byte buffer as text (MQFMT-STRING in the character set of the
 * queue manager, MQCCSI-Q-MGR), with the message and correlation ids then in the descriptor (COACCT01.cbl:467-472).
 */
@BusinessRule({"BR-COACCT01-016", "BR-COACCT01-018"})
public record AcctInquiryOutbound(String payload, AcctInquiryMessageIds ids) {

    public AcctInquiryOutbound {
        if (payload == null || payload.length() != AcctInquiryMessageArea.LENGTH) {
            throw new IllegalArgumentException("every message is " + AcctInquiryMessageArea.LENGTH + " characters");
        }
    }
}
