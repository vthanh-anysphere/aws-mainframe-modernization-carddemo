package com.carddemo.modernization.dateinquiry.application;

/** Port for EXEC CICS RETRIEVE INTO(MQTM) (CODATE01.cbl:140-144): the trigger message that started the run. */
public interface DateInquiryTrigger {

    DateInquiryTriggerData retrieve();
}
