package com.carddemo.modernization.accountinquiry.application;

/**
 * MQMD-MSGID and MQMD-CORRELID, PIC X(24) each. {@link #NONE} stands for MQMI-NONE / MQCI-NONE, whose values come
 * from the CMQ* copybooks that are not in the export (OQ-6-3): the adapter maps it to the transport's "no id".
 */
public record AcctInquiryMessageIds(String messageId, String correlationId) {

    public static final AcctInquiryMessageIds NONE = new AcctInquiryMessageIds("", "");

    public AcctInquiryMessageIds {
        if (messageId == null || correlationId == null) {
            throw new IllegalArgumentException("message and correlation ids are text; use NONE for none");
        }
    }
}
