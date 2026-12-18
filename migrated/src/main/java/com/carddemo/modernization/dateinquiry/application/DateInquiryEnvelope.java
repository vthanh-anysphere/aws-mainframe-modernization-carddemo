package com.carddemo.modernization.dateinquiry.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The parts of the shared MQ-MESSAGE-DESCRIPTOR that CODATE01 reads or sets: the message id, the correlation id and
 * the reply-to queue. CODATE01 uses one descriptor for every get and put, so a put carries whatever the last get
 * left in it. An empty id stands for MQMI-NONE / MQCI-NONE, whose values are in the CMQ* copybooks that are not
 * in the export (OQ-6-3).
 */
@BusinessRule("BR-CODATE01-012")
public record DateInquiryEnvelope(String messageId, String correlationId, String replyToQueue) {

    public static DateInquiryEnvelope initial() {
        return new DateInquiryEnvelope("", "", "");
    }

    /** MOVE MQMI-NONE TO MQMD-MSGID, MOVE MQCI-NONE TO MQMD-CORRELID before each get (CODATE01.cbl:292-293). */
    public DateInquiryEnvelope withNoIds() {
        return new DateInquiryEnvelope("", "", replyToQueue);
    }
}
