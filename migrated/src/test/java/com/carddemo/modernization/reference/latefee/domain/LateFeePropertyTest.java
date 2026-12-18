package com.carddemo.modernization.reference.latefee.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.Money;
import java.math.BigDecimal;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

class LateFeePropertyTest {

    private final LateFeeCalculator calculator = new LateFeeCalculator(LateFeeCalculatorTest.POLICY);

    @Property
    void anAssessedFeeIsAlwaysWithinTheLimitsAndAtTheFieldScale(@ForAll("balances") Money balance, @ForAll @IntRange(min = 0, max = 400) int daysLate,
                                                              @ForAll("statuses") String status) {
        Invoice invoice = new Invoice("INV", "CUST", LateFeeCalculatorTest.RUN.minusDays(daysLate), balance, status);
        Optional<Money> fee = calculator.feeFor(invoice, LateFeeCalculatorTest.RUN);
        assertThat(fee.isPresent()).isEqualTo(status.equals("O") && balance.amount().signum() > 0 && daysLate > 10);
        fee.ifPresent(f -> {
            assertThat(f.amount()).isBetween(new BigDecimal("5.00"), new BigDecimal("250.00"));
            assertThat(f.amount().scale()).isEqualTo(2);
        });
    }

    @Property
    void feeIsMonotonicInTheBalance(@ForAll("balances") Money a, @ForAll("balances") Money b) {
        Money low = a.min(b);
        Money high = a.max(b);
        if (low.amount().signum() <= 0) {
            return;
        }
        Invoice i = new Invoice("INV", "CUST", LateFeeCalculatorTest.RUN.minusDays(60), low, "O");
        Invoice j = new Invoice("INV", "CUST", LateFeeCalculatorTest.RUN.minusDays(60), high, "O");
        assertThat(calculator.feeFor(i, LateFeeCalculatorTest.RUN).orElseThrow())
                .isLessThanOrEqualTo(calculator.feeFor(j, LateFeeCalculatorTest.RUN).orElseThrow());
    }

    @Provide
    Arbitrary<Money> balances() {
        return Arbitraries.bigDecimals().between(new BigDecimal("-9999999.99"), new BigDecimal("9999999.99")).ofScale(2)
                .map(v -> Invoice.BALANCE.store(v, CobolRounding.TRUNCATION));
    }

    @Provide
    Arbitrary<String> statuses() {
        return Arbitraries.of("O", "P", "D", "X", " ");
    }
}
