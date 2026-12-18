package com.carddemo.modernization.accountinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.BigRange;
import net.jqwik.api.constraints.CharRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.NumericChars;
import net.jqwik.api.constraints.Scale;
import net.jqwik.api.constraints.StringLength;

/** Invariants of the COACCT01 message areas declared in modernization/evidence/poc/wave-0-coacct01.md. */
class AcctInquiryMessagePropertyTest {

    @Property
    @Label("BR-COACCT01-013 BR-COACCT01-018: found reply is 1,000 bytes, 252 of layout, and its amounts decode back")
    void found_reply_round_trips(@ForAll @LongRange(min = 0, max = 99_999_999_999L) long acctId,
            @ForAll @BigRange(min = "-9999999999.99", max = "9999999999.99") @Scale(2) BigDecimal balance,
            @ForAll @BigRange(min = "-9999999999.99", max = "9999999999.99") @Scale(2) BigDecimal debit,
            @ForAll @StringLength(10) @CharRange(from = ' ', to = '~') String groupId) {
        AccountRecord account = new AccountRecord(acctId, "Y", balance, balance, balance, "2014-11-20", "2025-05-20", "2025-05-20",
                debit, debit, "", groupId);

        String text = AcctInquiryReply.found(account).text();
        FixedRecord layout = AcctInquiryReply.responseLayout().read(
                Arrays.copyOf(text.getBytes(StandardCharsets.ISO_8859_1), AcctInquiryReply.FOUND_LENGTH));

        assertThat(text).hasSize(1000);
        assertThat(text.substring(AcctInquiryReply.FOUND_LENGTH)).isBlank();
        assertThat(layout.number("WS-ACCT-ID").longValueExact()).isEqualTo(acctId);
        assertThat(layout.number("WS-ACCT-CURR-BAL")).isEqualByComparingTo(balance);
        assertThat(layout.number("WS-ACCT-CURR-CYC-DEBIT")).isEqualByComparingTo(debit);
        assertThat(layout.text("WS-ACCT-GROUP-ID")).isEqualTo(groupId);
    }

    @Property
    @Label("BR-COACCT01-019: error record is 113 characters and keeps the codes' low-order digits without sign")
    void error_codes_are_low_order_digits(@ForAll long conditionCode, @ForAll long reasonCode) {
        AcctInquiryErrorRecord record = AcctInquiryErrorRecord.initial().withCodes(conditionCode, reasonCode);

        String text = record.text();
        assertThat(text).hasSize(AcctInquiryErrorRecord.LENGTH);
        assertThat(record.message()).hasSize(1000);
        assertThat(text.substring(54, 56)).isEqualTo(lowDigits(conditionCode, 2));
        assertThat(text.substring(58, 63)).isEqualTo(lowDigits(reasonCode, 5));
    }

    @Property
    @Label("BR-COACCT01-009: a received request replaces only the start of the buffer")
    void request_overlays_buffer(@ForAll @StringLength(max = 1000) @CharRange(from = ' ', to = '~') String previous,
            @ForAll @StringLength(max = 1000) @NumericChars @CharRange(from = 'A', to = 'Z') String payload) {
        AcctInquiryReceiveBuffer before = AcctInquiryReceiveBuffer.initial().hold(previous);

        AcctInquiryReceiveBuffer after = before.receive(payload);

        assertThat(after.content()).hasSize(1000);
        assertThat(after.content()).startsWith(payload);
        assertThat(after.content().substring(payload.length())).isEqualTo(before.content().substring(payload.length()));
    }

    private static String lowDigits(long value, int digits) {
        String abs = new BigDecimal(value).abs().toPlainString();
        String padded = "0".repeat(Math.max(0, digits - abs.length())) + abs;
        return padded.substring(padded.length() - digits);
    }
}
