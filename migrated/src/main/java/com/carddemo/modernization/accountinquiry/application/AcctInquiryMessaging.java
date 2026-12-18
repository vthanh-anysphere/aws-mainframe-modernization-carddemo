package com.carddemo.modernization.accountinquiry.application;

/**
 * The IBM MQ calls of COACCT01 (MQOPEN, MQGET, MQPUT, MQCLOSE) and the CICS SYNCPOINT that commits them, as one port.
 * Queue names are passed in from configuration and the trigger; the adapter owns handles, options and codes.
 * Gets and puts run under the unit of work: nothing is visible until {@link #commit()}.
 */
public interface AcctInquiryMessaging {

    /** MQOPEN for output (2100-OPEN-ERROR-QUEUE). */
    AcctInquiryMqStatus openErrorQueue(String queueName);

    /** MQOPEN for shared input, saving all context (2300-OPEN-INPUT-QUEUE). */
    AcctInquiryMqStatus openRequestQueue(String queueName);

    /** MQOPEN for output, passing all context (2400-OPEN-OUTPUT-QUEUE). */
    AcctInquiryMqStatus openReplyQueue(String queueName);

    /** MQGET under syncpoint with conversion, waiting up to {@code waitIntervalMillis} (3000-GET-REQUEST). */
    AcctInquiryReceipt receiveRequest(int waitIntervalMillis);

    /** MQPUT to the reply queue under syncpoint (4100-PUT-REPLY). */
    AcctInquiryMqStatus sendReply(AcctInquiryOutbound message);

    /** MQPUT to the error queue under syncpoint (9000-ERROR). */
    AcctInquiryMqStatus sendError(AcctInquiryOutbound message);

    /** EXEC CICS SYNCPOINT (4000-MAIN-PROCESS). */
    void commit();

    AcctInquiryMqStatus closeRequestQueue();

    AcctInquiryMqStatus closeReplyQueue();

    AcctInquiryMqStatus closeErrorQueue();
}
