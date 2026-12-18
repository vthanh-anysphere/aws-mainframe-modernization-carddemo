package com.carddemo.modernization.reference.latefee.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.Money;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LateFeeCalculatorTest {

    static final LateFeePolicy POLICY = new LateFeePolicy(new BigDecimal("0.015"),
            Money.of("5.00", LateFeeCalculator.FEE), Money.of("250.00", LateFeeCalculator.FEE), 10);
    static final LocalDate RUN = LocalDate.of(2026, 1, 31);

    private final LateFeeCalculator calculator = new LateFeeCalculator(POLICY);

    static Invoice invoice(String balance, LocalDate due, String status) {
        return new Invoice("INV0000001", "CUST0001", due, Money.of(balance, Invoice.BALANCE), status);
    }

    @Test
    @DisplayName("REF-LATEFEE-001 only open invoices past the grace period are assessed")
    void onlyOpenInvoicesPastGraceAreAssessed() {
        assertThat(calculator.feeFor(invoice("1000.00", RUN.minusDays(11), "O"), RUN)).isPresent();
        assertThat(calculator.feeFor(invoice("1000.00", RUN.minusDays(10), "O"), RUN)).isEmpty();
        assertThat(calculator.feeFor(invoice("1000.00", RUN.minusDays(40), "P"), RUN)).isEmpty();
        assertThat(calculator.feeFor(invoice("1000.00", RUN.minusDays(40), "X"), RUN)).isEmpty();
        assertThat(calculator.feeFor(invoice("-5.00", RUN.minusDays(40), "O"), RUN)).isEmpty();
    }

    @Test
    @DisplayName("REF-LATEFEE-002 fee is balance times rate, ROUNDED half away from zero")
    void feeIsRounded() {
        assertThat(calculator.feeFor(invoice("1234.50", RUN.minusDays(30), "O"), RUN).orElseThrow().amount()).isEqualByComparingTo("18.52");
    }

    @Test
    @DisplayName("REF-LATEFEE-003 fee is clamped to the minimum and maximum")
    void feeIsClamped() {
        assertThat(calculator.feeFor(invoice("10.00", RUN.minusDays(30), "O"), RUN).orElseThrow().amount()).isEqualByComparingTo("5.00");
        assertThat(calculator.feeFor(invoice("9999999.99", RUN.minusDays(30), "O"), RUN).orElseThrow().amount()).isEqualByComparingTo("250.00");
    }
}
