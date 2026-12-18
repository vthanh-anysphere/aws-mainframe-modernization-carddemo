package com.carddemo.modernization.dateinquiry.application;

import com.carddemo.modernization.dateinquiry.domain.DateInquiryErrorRecord;

/**
 * What one run leaves behind besides its messages.
 *
 * @param messageCount MQ-MSG-COUNT at the end of the run (never used by the legacy, BR-CODATE01-017)
 * @param errorFields  MQ-ERR-DISPLAY at the end of the run
 */
public record DateInquiryRun(long messageCount, DateInquiryErrorRecord errorFields) {
}
