package com.carddemo.modernization.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RecordAndDateTest {

    private static final RecordLayout LAYOUT = RecordLayout.builder("TEST-REC", 20, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("NAME", 0, 8)
            .display("AMOUNT", 8, "S9(5)V99")
            .packed("COUNT", 15, "S9(5)")
            .build();

    @Test
    void movesFollowCobolRules() {
        FixedRecord r = LAYOUT.blank().withText("NAME", "ABCDEFGHIJK").withNumber("AMOUNT", new BigDecimal("-12.34"));
        assertThat(r.text("NAME")).isEqualTo("ABCDEFGH");
        assertThat(r.withText("NAME", "AB").text("NAME")).isEqualTo("AB      ");
        assertThat(r.money("AMOUNT").amount()).isEqualByComparingTo("-12.34");
        assertThat(r.number("COUNT")).isEqualByComparingTo("0");
        assertThat(new String(r.toBytes(), 8, 7, StandardCharsets.US_ASCII)).isEqualTo("000123M");
        assertThat(r.toBytes()).hasSize(20);
    }

    @Test
    void overlappingFieldsAreRejected() {
        assertThatThrownBy(() -> RecordLayout.builder("BAD", 10, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
                .alphanumeric("A", 0, 6).alphanumeric("B", 4, 4).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("REDEFINES");
    }

    @Test
    void fixedAndLineSequentialFilesRoundTrip(@TempDir Path dir) throws Exception {
        FixedRecord a = LAYOUT.blank().withText("NAME", "ONE").withNumber("COUNT", new BigDecimal("7"));
        Path fixed = dir.resolve("F.DAT");
        RecordFiles.writeFixed(fixed, List.of(a, a));
        assertThat(Files.size(fixed)).isEqualTo(40);
        assertThat(RecordFiles.readFixed(fixed, LAYOUT)).containsExactly(a, a);

        Path lines = dir.resolve("L.TXT");
        RecordFiles.writeLines(lines, List.of("ABC   ", "D"), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.TRIM);
        assertThat(Files.readString(lines)).isEqualTo("ABC\nD\n");
        RecordFiles.writeLines(lines, List.of("ABC   "), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.KEEP);
        assertThat(Files.readString(lines)).isEqualTo("ABC   \n");
    }

    @Test
    void twoDigitYearsNeedAnExplicitWindow() {
        CobolDates.CenturyWindow from1950 = new CobolDates.CenturyWindow(1950);
        assertThat(CobolDates.fromYymmdd(491231, from1950)).isEqualTo(LocalDate.of(2049, 12, 31));
        assertThat(CobolDates.fromYymmdd(500101, from1950)).isEqualTo(LocalDate.of(1950, 1, 1));
        assertThat(CobolDates.fromYyddd(24060, new CobolDates.CenturyWindow(1980))).isEqualTo(LocalDate.of(2024, 2, 29));
        assertThat(CobolDates.toCcyymmdd(LocalDate.of(2026, 1, 31))).isEqualTo(20260131);
    }

    @Test
    void dayNumbersMatchTheIntrinsicFunctionsAndLanguageEnvironment() {
        assertThat(CobolDates.integerOfDate(LocalDate.of(1601, 1, 1))).isEqualTo(1);
        assertThat(CobolDates.lilian(LocalDate.of(1582, 10, 15))).isEqualTo(1);
        assertThat(CobolDates.dateOfInteger(CobolDates.integerOfDate(LocalDate.of(2026, 12, 17)))).isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(CobolDates.fromLilian(CobolDates.lilian(LocalDate.of(2000, 2, 29)))).isEqualTo(LocalDate.of(2000, 2, 29));
    }
}
