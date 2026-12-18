package com.carddemo.modernization.accountinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** MQ-ERR-DISPLAY (COACCT01.cbl:58-67) and the texts the steps move into it. */
class AcctInquiryErrorRecordTest {

    /** The 113-character layout written out field by field: 25 + 2 + 25 + 2 + 2 + 2 + 5 + 2 + 48. */
    static String line(String step, String text, String cc, String rc, String queue) {
        return String.format("%-25s  %-25s  %s  %s  %-48s", step, text, cc, rc, queue);
    }

    @Test
    @DisplayName("BR-COACCT01-019: INITIALIZE gives spaces and zero codes, 113 characters")
    void initial_record() {
        AcctInquiryErrorRecord record = AcctInquiryErrorRecord.initial();

        assertThat(record.text()).isEqualTo(line("", "", "00", "00000", "")).hasSize(113);
        assertThat(record.message()).hasSize(1000).startsWith(record.text()).endsWith(" ".repeat(887));
    }

    @Test
    @DisplayName("BR-COACCT01-019: codes keep only the low-order 2 and 5 digits, without sign")
    void codes_are_truncated_and_unsigned() {
        AcctInquiryErrorRecord record = AcctInquiryErrorRecord.initial().withCodes(-1234, 1_234_567);

        assertThat(record.text()).isEqualTo(line("", "", "34", "34567", ""));
    }

    @Test
    @DisplayName("BR-COACCT01-002: trigger failure is 'CICS RETREIVE' and 'RESP: ' RESP1 as 8 unsigned digits, 8 zeros, 'END'")
    void trigger_failure_text() {
        AcctInquiryErrorRecord record = AcctInquiryErrorRecord.initial().withTriggerFailure(-123_456_789);

        assertThat(record.text()).isEqualTo(line("CICS RETREIVE", "RESP: 2345678900000000END", "00", "00000", ""));
    }

    @Test
    @DisplayName("BR-COACCT01-015: file failure text is cut to 'ERROR WHILE READING ACCTF' and names the request queue")
    void file_failure_text() {
        AcctInquiryErrorRecord record = AcctInquiryErrorRecord.initial().withCodes(13, 80).withFileReadFailure("CARD.DEMO.REQUEST.ACCT");

        assertThat(record.text()).isEqualTo(line("", "ERROR WHILE READING ACCTF", "13", "00080", "CARD.DEMO.REQUEST.ACCT"));
    }

    @Test
    @DisplayName("BR-COACCT01-019: a field the step does not set keeps its earlier value")
    void unset_fields_keep_their_value() {
        AcctInquiryErrorRecord first = AcctInquiryErrorRecord.initial().withTriggerFailure(16).withQueueName("Q1");
        AcctInquiryErrorRecord second = first.withText(AcctInquiryErrorRecord.PUT_FAILED);

        assertThat(second.text()).isEqualTo(line("CICS RETREIVE", "MQPUT ERR", "00", "00000", "Q1"));
        assertThat(second).isNotEqualTo(first).hasSameHashCodeAs(AcctInquiryErrorRecord.initial().withTriggerFailure(16)
                .withQueueName("Q1").withText("MQPUT ERR"));
        assertThat(second.toString()).isEqualTo(second.text());
    }
}
