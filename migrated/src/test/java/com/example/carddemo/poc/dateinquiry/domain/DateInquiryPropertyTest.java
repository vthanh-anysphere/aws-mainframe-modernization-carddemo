package com.example.carddemo.poc.dateinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
class DateInquiryPropertyTest {

    @Property
    @Label("BR-CODATE01-008 codes are MOVEd unsigned into PIC 9(02) and 9(05): sign and high digits are lost")
    void codesKeepTheLowOrderDigits(@ForAll int conditionCode, @ForAll int reasonCode) {
        String text = ErrorDisplay.initial().withCodes(conditionCode, reasonCode).text();
        assertThat(text.substring(54, 56)).isEqualTo(lowDigits(conditionCode, 2));
        assertThat(text.substring(58, 63)).isEqualTo(lowDigits(reasonCode, 5));
        assertThat(text.substring(52, 54) + text.substring(56, 58) + text.substring(63, 65)).isBlank();
    }

    @Property
    @Label("BR-CODATE01-002 trigger failure: 'CICS RETRIEVE', 'RESP: ' RESP as 8 digits, RESP2 always 00000000, 'END'")
    void triggerFailureText(@ForAll int resp, @ForAll int resp2) {
        String text = ErrorDisplay.initial().withTriggerFailure(resp, resp2).text();
        assertThat(text.substring(0, 25)).isEqualTo("CICS RETRIEVE" + " ".repeat(12));
        assertThat(text.substring(27, 52)).isEqualTo("RESP: " + lowDigits(resp, 8) + "00000000" + "END");
    }

    @Property
    @Label("BR-CODATE01-005 BR-CODATE01-006 any instant: fixed positions of month, day, year, hours, minutes, seconds")
    void anyInstant(@ForAll("instants") LocalDateTime t) {
        String reply = DateReply.of(t, ":");
        assertThat(reply.substring(14, 24)).isEqualTo(
                lowDigits(t.getMonthValue(), 2) + "-" + lowDigits(t.getDayOfMonth(), 2) + "-" + lowDigits(t.getYear(), 4));
        assertThat(reply.substring(38, 46)).isEqualTo(
                lowDigits(t.getHour(), 2) + ":" + lowDigits(t.getMinute(), 2) + ":" + lowDigits(t.getSecond(), 2));
        assertThat(reply.substring(46)).isBlank();
    }

    @Provide
    Arbitrary<LocalDateTime> instants() {
        return Arbitraries.longs().between(0, 9999L * 366 * 86400 / 2)
                .map(s -> LocalDateTime.of(1900, 1, 1, 0, 0).plusSeconds(s));
    }

    private static String lowDigits(int value, int width) {
        String all = "0".repeat(width) + BigDecimal.valueOf(value).abs().toBigInteger();
        return all.substring(all.length() - width);
    }
}
