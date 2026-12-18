package com.carddemo.modernization.accountinquiry.adapter.logging;

import com.carddemo.modernization.accountinquiry.application.AcctInquiryConsole;
import com.carddemo.modernization.platform.cobol.BusinessRule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** DISPLAY MQ-ERR-DISPLAY becomes an error log line. The record holds queue names and codes only, no account data. */
public final class LoggingAcctInquiryConsole implements AcctInquiryConsole {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingAcctInquiryConsole.class);

    @Override
    @BusinessRule({"BR-COACCT01-005", "BR-COACCT01-019"})
    public void record(String line) {
        LOG.error("{}", line);
    }
}
