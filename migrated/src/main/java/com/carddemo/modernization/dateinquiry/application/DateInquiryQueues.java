package com.carddemo.modernization.dateinquiry.application;

/**
 * Messaging port replacing CODATE01's MQOPEN / MQGET / MQPUT / MQCLOSE calls. Queues are named, not handled by
 * handle. Every get and put is part of the run's unit of work (MQGMO-SYNCPOINT, MQPMO-SYNCPOINT), so nothing a
 * put sends is visible and nothing a get removes is gone until {@link DateInquiryUnitOfWork#commit()}.
 */
public interface DateInquiryQueues {

    /** MQOPEN with MQOO-INPUT-SHARED + MQOO-SAVE-ALL-CONTEXT + MQOO-FAIL-IF-QUIESCING (CODATE01.cbl:178-180). */
    DateInquiryQueueResult openForInput(String queueName);

    /** MQOPEN with MQOO-OUTPUT + MQOO-PASS-ALL-CONTEXT + MQOO-FAIL-IF-QUIESCING (CODATE01.cbl:212-214, 247-249). */
    DateInquiryQueueResult openForOutput(String queueName);

    /**
     * Receive request: MQGET of at most 1,000 bytes, waiting up to {@code waitMillis}, under the unit of work, with
     * data conversion, failing if the queue manager is quiescing (CODATE01.cbl:285-309).
     */
    DateInquiryReceipt receive(String queueName, long waitMillis, DateInquiryEnvelope descriptor);

    /**
     * Send reply: MQPUT of a 1,000-byte text message (MQFMT-STRING, the queue manager's CCSID) under the unit of
     * work with default context (CODATE01.cbl:370-390). The descriptor's ids become the message's ids.
     */
    DateInquiryQueueResult sendReply(String queueName, DateInquiryEnvelope descriptor, String payload);

    /** Send error: the same put on the error queue (CODATE01.cbl:409-427). */
    DateInquiryQueueResult sendError(String queueName, DateInquiryEnvelope descriptor, String payload);

    /** MQCLOSE with MQCO-NONE (CODATE01.cbl:456-523). */
    DateInquiryQueueResult close(String queueName);
}
