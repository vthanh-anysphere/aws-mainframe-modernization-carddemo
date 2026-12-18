package com.carddemo.modernization.dateinquiry.application;

/** Port for DISPLAY MQ-ERR-DISPLAY (CODATE01.cbl:269, 438): an error record that could not go to the error queue. */
public interface DateInquiryConsole {

    void show(String line);
}
