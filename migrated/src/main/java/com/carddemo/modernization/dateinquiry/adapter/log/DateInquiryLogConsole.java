package com.carddemo.modernization.dateinquiry.adapter.log;

import com.carddemo.modernization.dateinquiry.application.DateInquiryConsole;
import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * DISPLAY MQ-ERR-DISPLAY goes to the job log: here the application log, at error level. The record holds queue
 * names and codes only, no customer data.
 */
@BusinessRule({"BR-CODATE01-005", "BR-CODATE01-015"})
public final class DateInquiryLogConsole implements DateInquiryConsole {

    private static final System.Logger LOG = System.getLogger(DateInquiryLogConsole.class.getName());

    @Override
    public void show(String line) {
        LOG.log(System.Logger.Level.ERROR, line);
    }
}
