package com.carddemo.modernization.dateinquiry.application;

/**
 * The completion of one queue call. {@code ok} is MQ-CONDITION-CODE = MQCC-OK; the codes are the transport's own
 * values, copied into the error record as the legacy copies MQ-CONDITION-CODE and MQ-REASON-CODE. The CMQ*
 * copybooks are not in the export, so no MQ completion or reason code value is assumed (OQ-6-3).
 */
public record DateInquiryQueueResult(boolean ok, long completionCode, long reasonCode) {

    public static DateInquiryQueueResult ok(long completionCode, long reasonCode) {
        return new DateInquiryQueueResult(true, completionCode, reasonCode);
    }

    public static DateInquiryQueueResult failed(long completionCode, long reasonCode) {
        return new DateInquiryQueueResult(false, completionCode, reasonCode);
    }
}
