package com.example.carddemo.poc.accountinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import com.example.carddemo.shared.domain.Account;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/**
 * MQ completion and reason codes and CICS RESP values are not in the export (CMQV, DFHRESP), so the code fields are
 * checked for every int instead of for named values.
 */
class AccountInquiryPropertyTest {

    @Property
    @Label("BR-COACCT01-012 BR-COACCT01-010 codes are MOVEd unsigned into PIC 9(02) and 9(05): sign and high digits are lost")
    void codesKeepTheLowOrderDigits(@ForAll int conditionCode, @ForAll int reasonCode) {
        String text = ErrorDisplay.initial().withCodes(conditionCode, reasonCode).text();
        assertThat(text.substring(54, 56)).isEqualTo(lowDigits(conditionCode, 2));
        assertThat(text.substring(58, 63)).isEqualTo(lowDigits(reasonCode, 5));
        assertThat(text.substring(52, 54) + text.substring(56, 58) + text.substring(63, 65)).isBlank();
    }

    @Property
    @Label("BR-COACCT01-002 trigger failure: 'CICS RETREIVE', 'RESP: ' RESP as 8 digits, RESP2 always 00000000, 'END'")
    void triggerFailureText(@ForAll int resp, @ForAll int resp2) {
        String text = ErrorDisplay.initial().withTriggerFailure(resp, resp2).text();
        assertThat(text.substring(0, 25)).isEqualTo("CICS RETREIVE" + " ".repeat(12));
        assertThat(text.substring(27, 52)).isEqualTo("RESP: " + lowDigits(resp, 8) + "00000000" + "END");
    }

    @Property
    @Label("BR-COACCT01-008 amounts are 12 characters, 10 integer and 2 decimal digits, sign overpunched in the last one")
    void amountsAreUnedited(@ForAll("amounts") Money balance) {
        Account account = new Account(1L, "Y", balance, balance, balance, "2014-11-20", "2025-05-20", "2025-05-20",
                balance, balance, "A000000000", " ".repeat(10));
        String reply = AccountReplies.found(account);
        for (int offset : new int[] {52, 79, 104, 195, 219}) {
            String field = reply.substring(offset, offset + 12);
            assertThat(field.substring(0, 11)).containsOnlyDigits();
            assertThat(ZonedDecimal.decode(field.getBytes(StandardCharsets.US_ASCII), AccountReplies.AMOUNT,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH, ZonedDecimal.SignPosition.TRAILING)).isEqualTo(balance.amount());
            assertThat(field).doesNotContain(".", "-", "+", ",");
        }
    }

    @Provide
    Arbitrary<Money> amounts() {
        return Arbitraries.bigDecimals().between(new BigDecimal("-9999999999.99"), new BigDecimal("9999999999.99")).ofScale(2)
                .map(v -> Account.AMOUNT.store(v, CobolRounding.TRUNCATION));
    }

    private static String lowDigits(int value, int width) {
        String digits = BigDecimal.valueOf(value).abs().toBigInteger().toString();
        String padded = "0".repeat(width) + digits;
        return padded.substring(padded.length() - width);
    }
}
