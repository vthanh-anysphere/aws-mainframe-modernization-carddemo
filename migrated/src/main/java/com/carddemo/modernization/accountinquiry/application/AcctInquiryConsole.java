package com.carddemo.modernization.accountinquiry.application;

/** DISPLAY MQ-ERR-DISPLAY: the operator console, used only when the error queue itself cannot be used. */
@FunctionalInterface
public interface AcctInquiryConsole {

    void record(String line);
}
