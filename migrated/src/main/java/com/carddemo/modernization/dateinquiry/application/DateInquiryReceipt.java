package com.carddemo.modernization.dateinquiry.application;

/**
 * The outcome of one request read (MQGET, CODATE01.cbl:301-309).
 *
 * @param result             completion: {@code ok} is MQCC-OK
 * @param noMessageAvailable the reason is MQRC-NO-MSG-AVAILABLE (the wait interval passed with no message); the
 *                           legacy checks this reason only when the completion is not OK
 * @param envelope           the descriptor after the call: the request's ids on success, what the read left otherwise
 * @param payload            the request text (MQ-BUFFER); CODATE01 never examines it
 */
public record DateInquiryReceipt(DateInquiryQueueResult result, boolean noMessageAvailable, DateInquiryEnvelope envelope,
        String payload) {

    public static DateInquiryReceipt message(DateInquiryQueueResult ok, DateInquiryEnvelope envelope, String payload) {
        return new DateInquiryReceipt(ok, false, envelope, payload);
    }

    public static DateInquiryReceipt noMessage(DateInquiryQueueResult result, DateInquiryEnvelope envelope) {
        return new DateInquiryReceipt(result, true, envelope, "");
    }

    public static DateInquiryReceipt failed(DateInquiryQueueResult result, DateInquiryEnvelope envelope) {
        return new DateInquiryReceipt(result, false, envelope, "");
    }
}
