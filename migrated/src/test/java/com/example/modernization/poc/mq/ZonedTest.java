package com.example.modernization.poc.mq;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ZonedTest {

    private static String s9v99(String value) {
        return Zoned.signed(new BigDecimal(value), 10, 2);
    }

    @Test
    @DisplayName("BR-COACCT01-005 positive amounts overpunch the last digit with { A-I")
    void positive() {
        assertThat(s9v99("1000.00")).isEqualTo("00000010000{");
        assertThat(s9v99("194.00")).isEqualTo("00000001940{");
        assertThat(s9v99("0.01")).isEqualTo("00000000000A");
        assertThat(s9v99("9999999999.99")).isEqualTo("99999999999I");
        assertThat(s9v99("0")).isEqualTo("00000000000{");
    }

    @Test
    @DisplayName("BR-COACCT01-005 negative amounts overpunch the last digit with } J-R")
    void negative() {
        assertThat(s9v99("-1234.56")).isEqualTo("00000012345O");
        assertThat(s9v99("-0.10")).isEqualTo("00000000001}");
        assertThat(s9v99("-0.09")).isEqualTo("00000000000R");
        assertThat(s9v99("-25.01")).isEqualTo("00000000250J");
    }

    @Test
    @DisplayName("BR-COACCT01-005 MOVE truncates excess integer digits and decimals")
    void truncation() {
        assertThat(s9v99("12345678901.239")).isEqualTo("23456789012C");
    }
}
