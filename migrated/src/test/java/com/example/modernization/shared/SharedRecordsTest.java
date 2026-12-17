package com.example.modernization.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.modernization.shared.cobol.Pic;
import com.example.modernization.shared.record.AccountRecord;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SharedRecordsTest {

    @Test
    void decodesOverpunchedZonedDecimals() {
        assertThat(Pic.decodeSignedZoned("00000001940{", 2)).isEqualByComparingTo("194.00");
        assertThat(Pic.decodeSignedZoned("00000001940A", 2)).isEqualByComparingTo("194.01");
        assertThat(Pic.decodeSignedZoned("00000001940}", 2)).isEqualByComparingTo("-194.00");
        assertThat(Pic.decodeSignedZoned("00000001940R", 2)).isEqualByComparingTo("-194.09");
        assertThat(Pic.decodeSignedZoned("00000001940{", 2).scale()).isEqualTo(2);
        assertThatThrownBy(() -> Pic.decodeSignedZoned("0000000194 {", 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void encodeIsTheInverseOfDecode() {
        for (String s : List.of("00000001940{", "00000020200{", "00000000012J", "00000000000}")) {
            BigDecimal v = Pic.decodeSignedZoned(s, 2);
            String back = Pic.encodeSignedZoned(v, 12, 2);
            assertThat(back).isEqualTo(s.equals("00000000000}") ? "00000000000{" : s);
        }
    }

    @Test
    void picXPadsAndTruncates() {
        assertThat(Pic.x("AB", 4)).isEqualTo("AB  ");
        assertThat(Pic.x("ABCDEF", 4)).isEqualTo("ABCD");
        assertThat(Pic.nine(-42, 5)).isEqualTo("00042");
        assertThat(Pic.nine(1234567, 5)).isEqualTo("34567");
    }

    @Test
    void decodesTheSeedAccountFileWithTheCopybookOffsets() throws IOException {
        Path seed = Path.of("../app/data/ASCII/acctdata.txt");
        List<String> lines = Files.readAllLines(seed);
        AccountRecord first = AccountRecord.fromFixed(lines.get(0).replace("\r", ""));
        assertThat(first.acctId()).isEqualTo(1L);
        assertThat(first.acctActiveStatus()).isEqualTo("Y");
        assertThat(first.acctCurrBal()).isEqualByComparingTo("194.00");
        assertThat(first.acctCreditLimit()).isEqualByComparingTo("2020.00");
        assertThat(first.acctCashCreditLimit()).isEqualByComparingTo("1020.00");
        assertThat(first.acctOpenDate()).isEqualTo("2014-11-20");
        assertThat(first.acctExpirationDate()).isEqualTo("2025-05-20");
        for (String line : lines) {
            if (!line.isBlank()) {
                AccountRecord.fromFixed(line.replace("\r", ""));
            }
        }
    }
}
