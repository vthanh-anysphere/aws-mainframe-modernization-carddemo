package com.carddemo.modernization.dateinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

class DateInquiryTextPropertyTest {

    @Provide
    Arbitrary<LocalDateTime> clockValues() {
        return Combinators.combine(
                        Arbitraries.integers().between(1900, 9999),
                        Arbitraries.integers().between(1, 12),
                        Arbitraries.integers().between(1, 28),
                        Arbitraries.integers().between(0, 23),
                        Arbitraries.integers().between(0, 59),
                        Arbitraries.integers().between(0, 59))
                .as(LocalDateTime::of);
    }

    @Property
    @Label("BR-CODATE01-010 BR-CODATE01-011 BR-CODATE01-014: reply is labels + MM-DD-YYYY + time, padded to 1,000 bytes")
    void replyLayout(@ForAll("clockValues") LocalDateTime now, @ForAll("separators") char sep) {
        String reply = DateInquiryReplyText.compose(now, sep);

        assertThat(reply).hasSize(1000);
        assertThat(reply.substring(0, 14)).isEqualTo("SYSTEM DATE : ");
        String date = reply.substring(14, 24);
        assertThat(date).matches("\\d\\d-\\d\\d-\\d{4}");
        assertThat(Integer.parseInt(date.substring(0, 2))).isEqualTo(now.getMonthValue());
        assertThat(Integer.parseInt(date.substring(3, 5))).isEqualTo(now.getDayOfMonth());
        assertThat(Integer.parseInt(date.substring(6, 10))).isEqualTo(now.getYear());
        assertThat(reply.substring(24, 38)).isEqualTo("SYSTEM TIME : ");
        String time = reply.substring(38, 46);
        assertThat(time.charAt(2)).isEqualTo(sep);
        assertThat(time.charAt(5)).isEqualTo(sep);
        assertThat(Integer.parseInt(time.substring(0, 2))).isEqualTo(now.getHour());
        assertThat(Integer.parseInt(time.substring(3, 5))).isEqualTo(now.getMinute());
        assertThat(Integer.parseInt(time.substring(6, 8))).isEqualTo(now.getSecond());
        assertThat(reply.substring(46)).isBlank();
    }

    @Provide
    Arbitrary<Character> separators() {
        return Arbitraries.of(':', '.', ' ');
    }

    @Property
    @Label("BR-CODATE01-015: error record keeps the column layout and only the low-order unsigned code digits")
    void errorRecordLayout(@ForAll int completion, @ForAll int reason, @ForAll("queueNames") String queue) {
        DateInquiryErrorRecord r = DateInquiryErrorRecord.initial()
                .failed(completion, reason, queue, DateInquiryErrorRecord.REQUEST_READ_FAILED);
        String text = r.text();

        assertThat(text).hasSize(113);
        assertThat(text.substring(0, 27)).isBlank();
        assertThat(text.substring(27, 52)).isEqualTo(String.format("%-25s", "INP MQGET ERR:"));
        assertThat(text.substring(52, 54)).isEqualTo("  ");
        assertThat(text.substring(54, 56)).isEqualTo(String.format("%02d", Math.abs((long) completion) % 100));
        assertThat(text.substring(56, 58)).isEqualTo("  ");
        assertThat(text.substring(58, 63)).isEqualTo(String.format("%05d", Math.abs((long) reason) % 100_000));
        assertThat(text.substring(63, 65)).isEqualTo("  ");
        assertThat(text.substring(65)).isEqualTo(String.format("%-48.48s", queue));
        assertThat(r.payload()).hasSize(1000).startsWith(text);
        assertThat(r.payload().substring(113)).isBlank();
    }

    @Provide
    Arbitrary<String> queueNames() {
        return Arbitraries.strings().withChars("ABCDEFGHIJKLMNOPQRSTUVWXYZ.").ofMinLength(1).ofMaxLength(60);
    }

    @Property
    @Label("BR-CODATE01-002: trigger failure text is 'RESP: ' + 8 digits + '00000000' + 'END', 25 characters")
    void triggerFailureText(@ForAll int resp, @ForAll int resp2) {
        String text = DateInquiryErrorRecord.initial().triggerFailed(resp, resp2).field("MQ-APPL-RETURN-MESSAGE");

        assertThat(text).hasSize(25)
                .isEqualTo("RESP: " + String.format("%08d", Math.abs((long) resp) % 100_000_000L) + "00000000END");
    }

    @Property
    @Label("BR-CODATE01-017: the 9-digit message count keeps its low-order digits")
    void messageCountWraps(@ForAll @IntRange(min = 0, max = 50) int steps) {
        DateInquiryMessageCount c = DateInquiryMessageCount.start();
        for (int i = 0; i < steps; i++) {
            c = c.next();
        }
        assertThat(c.asLong()).isEqualTo(steps);
    }
}
