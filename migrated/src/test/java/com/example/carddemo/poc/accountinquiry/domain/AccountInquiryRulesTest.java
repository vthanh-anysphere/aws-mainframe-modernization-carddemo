package com.example.carddemo.poc.accountinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.carddemo.platform.cobol.InvalidNumericDataException;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import com.example.carddemo.shared.domain.Account;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Characterisation tests derived from app/app-vsam-mq/cbl/COACCT01.cbl; there are no golden captures for CICS/MQ. */
class AccountInquiryRulesTest {

    /** app/data/ASCII/acctdata.txt:1, ACCT-ID 1 (300 bytes, ASCII with overpunched signs). */
    static final String ACCOUNT_1 = "00000000001Y00000001940{00000020200{00000010200{2014-11-202025-05-202025-05-20"
            + "00000000000{00000000000{A000000000" + " ".repeat(10) + " ".repeat(178);

    static Account account1() {
        return CopybookLayouts.toAccount(CopybookLayouts.ACCOUNT_RECORD.read(ACCOUNT_1.getBytes(StandardCharsets.US_ASCII)));
    }

    static AccountInquiryRequest request(String body) {
        return AccountInquiryRequest.from(RequestBuffer.initial().receive(body));
    }

    @Test
    @DisplayName("BR-COACCT01-004 positions 1-4 are the function, 5-15 the 11-digit account number, 16-1000 are ignored")
    void requestLayout() {
        // Function 'INQA' (COACCT01.cbl:393) and ACCT-ID 1 (acctdata.txt:1).
        AccountInquiryRequest r = request("INQA00000000001" + "IGNORED");
        assertThat(r.function()).isEqualTo("INQA");
        assertThat(r.accountKeyText()).isEqualTo("00000000001");
        assertThat(r.accountId()).isEqualTo(1L);
        assertThat(r.isAccountInquiry()).isTrue();
    }

    @Test
    @DisplayName("BR-COACCT01-004 MQ-BUFFER is not cleared: a short request keeps the tail of the previous reply")
    void shortRequestKeepsTheBufferTail() {
        RequestBuffer afterReply = RequestBuffer.initial().receive("INQA00000000001").afterSend(AccountReplies.found(account1()));
        // 13 characters: positions 14-15 come from the reply, "ACCOUNT ID : 00000000001" (COACCT01.cbl:132-134).
        AccountInquiryRequest r = AccountInquiryRequest.from(afterReply.receive("INQA000000000"));
        assertThat(r.accountKeyText()).isEqualTo("00000000000");
        assertThat(r.message().substring(13, 30)).isEqualTo("00000000001ACCOUN");
    }

    @Test
    @DisplayName("BR-COACCT01-005 only 'INQA' with a key above zero is an inquiry; the reply echoes both fields as received")
    void invalidRequests() {
        AccountInquiryRequest zeroKey = request("INQA00000000000");
        assertThat(zeroKey.isAccountInquiry()).isFalse();
        assertThat(AccountReplies.invalidRequest(zeroKey))
                .hasSize(1000)
                .startsWith("INVALID REQUEST PARAMETERS ACCT ID : 00000000000FUNCTION : INQA")
                .endsWith(" ".repeat(1000 - 63));

        // The account request of app/app-vsam-mq/README.md:116-119 ('ACCT', an 8-character id, the account) is not INQA.
        AccountInquiryRequest readmeFormat = request("ACCTREQ0000100000000001");
        assertThat(readmeFormat.isAccountInquiry()).isFalse();
        assertThat(AccountReplies.invalidRequest(readmeFormat).stripTrailing())
                .isEqualTo("INVALID REQUEST PARAMETERS ACCT ID : REQ00001000FUNCTION : ACCT");

        assertThat(request("inqa00000000001").isAccountInquiry()).isFalse();
    }

    @Test
    @DisplayName("BR-COACCT01-005 a non-numeric key under INQA has no defined legacy result and stops the call (open question)")
    void nonNumericKey() {
        assertThat(request("ACCT        ").isAccountInquiry()).isFalse();
        assertThatThrownBy(() -> request("INQA0000000000A").isAccountInquiry()).isInstanceOf(InvalidNumericDataException.class);
        assertThatThrownBy(() -> request("INQA").isAccountInquiry()).isInstanceOf(InvalidNumericDataException.class);
    }

    @Test
    @DisplayName("BR-COACCT01-007 BR-COACCT01-008 the found reply is the 252-byte WS-ACCT-RESPONSE, unedited, then spaces")
    void foundReply() {
        String expected = "ACCOUNT ID : 00000000001"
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
        assertThat(expected).hasSize(252);
        String reply = AccountReplies.found(account1());
        assertThat(reply).hasSize(1000).isEqualTo(expected + " ".repeat(748));
        // ACCT-ADDR-ZIP (CVACT01Y.cpy:15) holds 'A000000000' in the export and is not part of the reply.
        assertThat(reply).doesNotContain("A000000000");
    }

    @Test
    @DisplayName("BR-COACCT01-009 not found: 'INVALID REQUEST PARAMETERS ACCT ID : ' and the 11 digits, 48 characters")
    void notFoundReply() {
        // ACCT-ID 51: acctdata.txt holds accounts 1 to 50 only.
        assertThat(AccountReplies.notFound(request("INQA00000000051")))
                .hasSize(1000)
                .isEqualTo("INVALID REQUEST PARAMETERS ACCT ID : 00000000051" + " ".repeat(952));
    }

    @Test
    @DisplayName("BR-COACCT01-012 the error record is MQ-ERR-DISPLAY (113 characters) padded with spaces to 1000")
    void errorRecordLayout() {
        ErrorDisplay initial = ErrorDisplay.initial();
        assertThat(initial.text()).isEqualTo(" ".repeat(25) + "  " + " ".repeat(25) + "  00  00000  " + " ".repeat(48));
        ErrorDisplay failed = initial.withFailure(ErrorDisplay.GET_FAILED, "CARD.DEMO.ERROR");
        assertThat(failed.text().substring(27, 52)).isEqualTo("INP MQGET ERR:" + " ".repeat(11));
        assertThat(failed.text().substring(65)).isEqualTo("CARD.DEMO.ERROR" + " ".repeat(33));
        assertThat(failed.errorRecord()).hasSize(1000).startsWith(failed.text()).endsWith(" ".repeat(887));
    }

    @Test
    @DisplayName("BR-COACCT01-010 'ERROR WHILE READING ACCTFILE' arrives cut to the 25-byte message field")
    void accountReadFailureText() {
        assertThat(ErrorDisplay.initial().withFailure(ErrorDisplay.ACCOUNT_READ_FAILED, "Q").text().substring(27, 52))
                .isEqualTo("ERROR WHILE READING ACCTF");
    }
}
