package com.carddemo.modernization.dateinquiry.application;

import com.carddemo.modernization.dateinquiry.domain.DateInquiryErrorRecord;
import com.carddemo.modernization.dateinquiry.domain.DateInquiryMessageCount;

/**
 * The working fields one run carries from paragraph to paragraph, as a value. CODATE01 IS INITIAL
 * (CODATE01.cbl:2), so every run starts from {@link #start()}.
 *
 * @param errorFields    MQ-ERR-DISPLAY
 * @param descriptor     MQ-MESSAGE-DESCRIPTOR (ids and reply-to queue)
 * @param inputQueue     INPUT-QUEUE-NAME
 * @param replyQueue     REPLY-QUEUE-NAME
 * @param inputOpen      REPLY-QUEUE-OPEN, which the legacy sets when the request queue opens (CODATE01.cbl:194)
 * @param replyOpen      RESP-QUEUE-OPEN, set when the reply queue opens (CODATE01.cbl:228)
 * @param errorOpen      ERR-QUEUE-OPEN
 * @param noMoreMessages NO-MORE-MSGS
 * @param ended          8000-TERMINATION has run (EXEC CICS RETURN)
 * @param count          MQ-MSG-COUNT
 */
record DateInquiryRunState(DateInquiryErrorRecord errorFields, DateInquiryEnvelope descriptor, String inputQueue,
        String replyQueue, boolean inputOpen, boolean replyOpen, boolean errorOpen, boolean noMoreMessages,
        boolean ended, DateInquiryMessageCount count) {

    static DateInquiryRunState start() {
        return new DateInquiryRunState(DateInquiryErrorRecord.initial(), DateInquiryEnvelope.initial(), "", "",
                false, false, false, false, false, DateInquiryMessageCount.start());
    }

    DateInquiryRunState withErrorFields(DateInquiryErrorRecord fields) {
        return new DateInquiryRunState(fields, descriptor, inputQueue, replyQueue, inputOpen, replyOpen, errorOpen,
                noMoreMessages, ended, count);
    }

    DateInquiryRunState withCodes(DateInquiryQueueResult result) {
        return withErrorFields(errorFields.withCodes(result.completionCode(), result.reasonCode()));
    }

    DateInquiryRunState failed(DateInquiryQueueResult result, String queueName, String message) {
        return withErrorFields(errorFields.failed(result.completionCode(), result.reasonCode(), queueName, message));
    }

    DateInquiryRunState withDescriptor(DateInquiryEnvelope envelope) {
        return new DateInquiryRunState(errorFields, envelope, inputQueue, replyQueue, inputOpen, replyOpen, errorOpen,
                noMoreMessages, ended, count);
    }

    DateInquiryRunState withQueues(String input, String reply) {
        return new DateInquiryRunState(errorFields, descriptor, input, reply, inputOpen, replyOpen, errorOpen,
                noMoreMessages, ended, count);
    }

    DateInquiryRunState withOpen(boolean input, boolean reply, boolean error) {
        return new DateInquiryRunState(errorFields, descriptor, inputQueue, replyQueue, input, reply, error,
                noMoreMessages, ended, count);
    }

    DateInquiryRunState withNoMoreMessages() {
        return new DateInquiryRunState(errorFields, descriptor, inputQueue, replyQueue, inputOpen, replyOpen, errorOpen,
                true, ended, count);
    }

    DateInquiryRunState withEnded() {
        return new DateInquiryRunState(errorFields, descriptor, inputQueue, replyQueue, inputOpen, replyOpen, errorOpen,
                noMoreMessages, true, count);
    }

    DateInquiryRunState counted() {
        return new DateInquiryRunState(errorFields, descriptor, inputQueue, replyQueue, inputOpen, replyOpen, errorOpen,
                noMoreMessages, ended, count.next());
    }
}
