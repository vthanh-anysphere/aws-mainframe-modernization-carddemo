package com.carddemo.modernization.accountinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.shared.domain.AccountRecord;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Reply texts of 4000-PROCESS-REQUEST-REPLY (COACCT01.cbl:390-457). The account is record 1 of the legacy sample
 * file app/data/ASCII/acctdata.txt:1, whose amounts are written with the same trailing overpunch the reply uses.
 */
class AcctInquiryReplyTest {

    static final AccountRecord SAMPLE_ACCOUNT_1 = new AccountRecord(1L, "Y", new BigDecimal("194.00"), new BigDecimal("2020.00"),
            new BigDecimal("1020.00"), "2014-11-20", "2025-05-20", "2025-05-20", new BigDecimal("0.00"), new BigDecimal("0.00"),
            "A000000000", "          ");

    static final String SAMPLE_ACCOUNT_1_REPLY = "ACCOUNT ID : 00000000001"
            + "ACCOUNT STATUS : Y"
            + "BALANCE : 00000001940{"
            + "CREDIT LIMIT : 00000020200{"
            + "CASH LIMIT : 00000010200{"
            + "OPEN DATE : 2014-11-20"
            + "EXPR DATE : 2025-05-20"
            + "REIS DATE : 2025-05-20"
            + "CREDIT BAL : 00000000000{"
            + "DEBIT BAL : 00000000000{"
            + "GROUP ID : " + " ".repeat(10);

    private static String padded(String text) {
        return text + " ".repeat(1000 - text.length());
    }

    private static AcctInquiryRequest request(String function, String key) {
        return new AcctInquiryRequest(function, key);
    }

    @Test
    @DisplayName("BR-COACCT01-012 BR-COACCT01-013: found reply is the 252-character labelled layout, space-padded to 1,000")
    void found_reply_layout() {
        AcctInquiryReply reply = AcctInquiryReply.found(SAMPLE_ACCOUNT_1);

        assertThat(SAMPLE_ACCOUNT_1_REPLY).hasSize(AcctInquiryReply.FOUND_LENGTH);
        assertThat(reply.text()).isEqualTo(padded(SAMPLE_ACCOUNT_1_REPLY));
    }

    @Test
    @DisplayName("BR-COACCT01-013: amounts carry no decimal point and the sign is overpunched in the last digit")
    void negative_amounts_are_overpunched() {
        AccountRecord negative = new AccountRecord(2L, "Y", new BigDecimal("-12.34"), new BigDecimal("-0.01"), new BigDecimal("9999999999.99"),
                "2013-06-19", "2024-08-11", "2024-08-11", new BigDecimal("-100.00"), new BigDecimal("5.05"), "", "GRP1");

        String text = AcctInquiryReply.found(negative).text();

        assertThat(text.substring(52, 64)).isEqualTo("00000000123M");
        assertThat(text.substring(79, 91)).isEqualTo("00000000000J");
        assertThat(text.substring(104, 116)).isEqualTo("99999999999I");
        assertThat(text.substring(195, 207)).isEqualTo("00000001000}");
        assertThat(text.substring(219, 231)).isEqualTo("00000000050E");
        assertThat(text.substring(242, 252)).isEqualTo("GRP1      ");
    }

    @Test
    @DisplayName("BR-COACCT01-022: an inactive account is returned like an active one, its status at position 42")
    void inactive_account_is_returned() {
        AccountRecord inactive = new AccountRecord(1L, "N", SAMPLE_ACCOUNT_1.currBal(), SAMPLE_ACCOUNT_1.creditLimit(),
                SAMPLE_ACCOUNT_1.cashCreditLimit(), SAMPLE_ACCOUNT_1.openDate(), SAMPLE_ACCOUNT_1.expiraionDate(),
                SAMPLE_ACCOUNT_1.reissueDate(), SAMPLE_ACCOUNT_1.currCycCredit(), SAMPLE_ACCOUNT_1.currCycDebit(),
                SAMPLE_ACCOUNT_1.addrZip(), SAMPLE_ACCOUNT_1.groupId());

        String text = AcctInquiryReply.found(inactive).text();

        assertThat(text.charAt(41)).isEqualTo('N');
        assertThat(text.substring(0, 41) + text.substring(42)).isEqualTo(padded(SAMPLE_ACCOUNT_1_REPLY).substring(0, 41)
                + padded(SAMPLE_ACCOUNT_1_REPLY).substring(42));
    }

    @Test
    @DisplayName("BR-COACCT01-014: not found replies 'INVALID REQUEST PARAMETERS ACCT ID : ' and the key, 48 characters")
    void not_found_reply() {
        AcctInquiryReply reply = AcctInquiryReply.notFound(request("INQA", "00000000099"));

        assertThat(reply.text()).isEqualTo(padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000099"));
        assertThat(reply.text().stripTrailing()).hasSize(48);
    }

    @Test
    @DisplayName("BR-COACCT01-010: an invalid request adds 'FUNCTION : ' and the function with no space before it, 63 characters")
    void invalid_request_reply() {
        AcctInquiryReply reply = AcctInquiryReply.invalidRequest(request("INQB", "00000000001"));

        assertThat(reply.text()).isEqualTo(padded("INVALID REQUEST PARAMETERS ACCT ID : 00000000001FUNCTION : INQB"));
        assertThat(reply.text().stripTrailing()).hasSize(63);
    }

    @Test
    @DisplayName("BR-COACCT01-010: only function 'INQA' with a key greater than zero is looked up")
    void lookup_condition() {
        assertThat(request("INQA", "00000000001").isAccountLookup()).isTrue();
        assertThat(request("INQA", "99999999999").isAccountLookup()).isTrue();
        assertThat(request("INQA", "00000000000").isAccountLookup()).isFalse();
        assertThat(request("inqa", "00000000001").isAccountLookup()).isFalse();
        assertThat(request("INQB", "00000000001").isAccountLookup()).isFalse();
        assertThat(request("INQA", "0000000001 ").isAccountLookup()).as("non-numeric key, OQ-6-1-AcctInquiry").isFalse();
    }

    @Test
    @DisplayName("BR-COACCT01-009 BR-COACCT01-011: function is bytes 1-4 and the account number bytes 5-15 of the buffer")
    void request_layout() {
        AcctInquiryReceiveBuffer buffer = AcctInquiryReceiveBuffer.initial().receive("INQA00000000042REST OF MESSAGE");

        AcctInquiryRequest request = AcctInquiryRequest.from(buffer);

        assertThat(request.function()).isEqualTo("INQA");
        assertThat(request.accountKey()).isEqualTo("00000000042");
        assertThat(request.accountNumber()).isEqualTo(42L);
    }

    @Test
    @DisplayName("BR-COACCT01-009: a short request is completed from the bytes the buffer held before")
    void short_request_reads_previous_buffer_bytes() {
        AcctInquiryReceiveBuffer afterReply = AcctInquiryReceiveBuffer.initial().hold(padded(SAMPLE_ACCOUNT_1_REPLY));

        AcctInquiryRequest request = AcctInquiryRequest.from(afterReply.receive("INQA"));

        assertThat(request.function()).isEqualTo("INQA");
        assertThat(request.accountKey()).isEqualTo("UNT ID : 00");
    }

    @Test
    @DisplayName("BR-COACCT01-018: the message area is 1,000 characters, cut on the right")
    void message_area_is_1000() {
        assertThat(AcctInquiryMessageArea.fill("X")).hasSize(1000).startsWith("X ");
        assertThat(AcctInquiryMessageArea.fill("Y".repeat(1200))).isEqualTo("Y".repeat(1000));
        assertThat(AcctInquiryReceiveBuffer.initial().receive("Z".repeat(1001)).content()).isEqualTo("Z".repeat(1000));
    }
}
