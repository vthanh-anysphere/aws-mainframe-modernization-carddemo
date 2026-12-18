package com.carddemo.modernization.dateinquiry.adapter.cics;

import com.carddemo.modernization.dateinquiry.application.DateInquiryTrigger;
import com.carddemo.modernization.dateinquiry.application.DateInquiryTriggerData;
import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * Facade for EXEC CICS RETRIEVE INTO(MQTM) (CODATE01.cbl:140-144): the trigger monitor (or the scheduler that
 * replaces it) starts the run with the trigger data, and the run reads it once.
 */
@BusinessRule({"BR-CODATE01-001", "BR-CODATE01-002"})
public final class DateInquiryStartTrigger implements DateInquiryTrigger {

    private final DateInquiryTriggerData data;

    public DateInquiryStartTrigger(DateInquiryTriggerData data) {
        this.data = data;
    }

    /** Started by a trigger message for {@code requestQueue} (MQTM-QNAME). */
    public static DateInquiryStartTrigger forQueue(String requestQueue) {
        return new DateInquiryStartTrigger(DateInquiryTriggerData.normal(requestQueue));
    }

    @Override
    public DateInquiryTriggerData retrieve() {
        return data;
    }
}
