package com.carddemo.modernization.dateinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.Money;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DateInquiryReplyTextTest {

    @Test
    @DisplayName("BR-CODATE01-011: the reply text is 46 characters with no space before SYSTEM TIME")
    void replyTextExactBytes() {
        String reply = DateInquiryReplyText.compose(LocalDateTime.of(2026, 3, 7, 9, 5, 1), ':');

        assertThat(reply.substring(0, 46)).isEqualTo("SYSTEM DATE : 03-07-2026SYSTEM TIME : 09:05:01");
        assertThat(reply).hasSize(1000).endsWith(" ".repeat(954));
    }

    @Test
    @DisplayName("BR-CODATE01-010: FORMATTIME MMDDYYYY with DATESEP('-') and TIME with the configured separator")
    void dateAndTimeFields() {
        LocalDateTime t = LocalDateTime.of(999, 12, 31, 23, 59, 59);
        assertThat(DateInquiryReplyText.mmDdYyyy(t)).isEqualTo("12-31-0999");
        assertThat(DateInquiryReplyText.time(t, '.')).isEqualTo("23.59.59");
    }

    @Test
    @DisplayName("BR-CODATE01-015: the error record text, column for column")
    void errorRecordExactBytes() {
        DateInquiryErrorRecord r = DateInquiryErrorRecord.initial()
                .failed(-123, 1234567, "CARD.DEMO.ERROR", DateInquiryErrorRecord.PUT_FAILED);

        String expected = " ".repeat(25) + "  " + String.format("%-25s", "MQPUT ERR") + "  " + "23" + "  " + "34567"
                + "  " + String.format("%-48s", "CARD.DEMO.ERROR");
        assertThat(r.text()).isEqualTo(expected).hasSize(113);
    }

    @Test
    @DisplayName("BR-CODATE01-015: INITIALIZE leaves spaces and zero codes")
    void initialRecord() {
        assertThat(DateInquiryErrorRecord.initial().text())
                .isEqualTo(" ".repeat(54) + "00" + "  " + "00000" + " ".repeat(50));
    }

    @Test
    @DisplayName("BR-CODATE01-002: CICS RETRIEVE step, response digits, and the secondary code always zero")
    void triggerFailedKeepsCodesAndQueue() {
        DateInquiryErrorRecord r = DateInquiryErrorRecord.initial().withCodes(4, 17).triggerFailed(-13, 99);

        assertThat(r.field("MQ-ERROR-PARA")).isEqualTo(String.format("%-25s", "CICS RETRIEVE"));
        assertThat(r.field("MQ-APPL-RETURN-MESSAGE")).isEqualTo("RESP: 0000001300000000END");
        assertThat(r.field("MQ-APPL-CONDITION-CODE")).isEqualTo("04");
        assertThat(r.field("MQ-APPL-REASON-CODE")).isEqualTo("00017");
        assertThat(r.field("MQ-APPL-QUEUE-NAME")).isBlank();
    }

    @Test
    @DisplayName("BR-CODATE01-017: ADD 1 to PIC 9(09) at 999999999 keeps the low-order digits")
    void counterWrapsAtNineDigits() {
        DateInquiryMessageCount top = new DateInquiryMessageCount(
                new Money(new BigDecimal("999999999"), DateInquiryMessageCount.PIC));
        assertThat(top.next().asLong()).isZero();
    }

    @Test
    @DisplayName("BR-CODATE01-014: a text longer than the 1,000-byte buffer is cut")
    void padToMessageCuts() {
        assertThat(DateInquiryReplyText.padToMessage("x".repeat(1200))).hasSize(1000);
    }
}
