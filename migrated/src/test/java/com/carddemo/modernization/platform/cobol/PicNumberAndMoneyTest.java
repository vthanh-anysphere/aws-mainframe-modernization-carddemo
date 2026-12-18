package com.carddemo.modernization.platform.cobol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PicNumberAndMoneyTest {

    private static final PicNumber S5V2 = PicNumber.of("S9(5)V99");

    @Test
    void parsesPictures() {
        assertThat(PicNumber.of("S9(7)V99")).isEqualTo(new PicNumber(7, 2, true));
        assertThat(PicNumber.of("999V9(3)")).isEqualTo(new PicNumber(3, 3, false));
        assertThat(PicNumber.of("SV99")).isEqualTo(new PicNumber(0, 2, true));
        assertThatThrownBy(() -> PicNumber.of("ZZ9.99")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PicNumber.of("9(3)PP")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void roundedIsNearestAwayFromZeroAndPlainStoreTruncates() {
        assertThat(S5V2.store(new BigDecimal("1.005"), CobolRounding.NEAREST_AWAY_FROM_ZERO).amount()).isEqualByComparingTo("1.01");
        assertThat(S5V2.store(new BigDecimal("-1.005"), CobolRounding.NEAREST_AWAY_FROM_ZERO).amount()).isEqualByComparingTo("-1.01");
        assertThat(S5V2.store(new BigDecimal("1.009"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("1.00");
        assertThat(S5V2.store(new BigDecimal("-1.009"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("-1.00");
        assertThat(S5V2.store(new BigDecimal("1.005"), CobolRounding.NEAREST_EVEN).amount()).isEqualByComparingTo("1.00");
    }

    @Test
    void highOrderDigitsAreCutWithoutErrorLikeAMove() {
        assertThat(S5V2.store(new BigDecimal("123456.78"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("23456.78");
        assertThat(S5V2.store(new BigDecimal("-123456.78"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("-23456.78");
    }

    @Test
    void onSizeErrorRejectsInsteadOfCutting() {
        assertThatThrownBy(() -> S5V2.storeOnSizeError(new BigDecimal("123456.78"), CobolRounding.TRUNCATION))
                .isInstanceOf(SizeErrorException.class);
        assertThatThrownBy(() -> S5V2.storeOnSizeError(new BigDecimal("1.005"), CobolRounding.PROHIBITED))
                .isInstanceOf(SizeErrorException.class);
    }

    @Test
    void unsignedFieldsKeepTheAbsoluteValue() {
        assertThat(PicNumber.of("9(3)V9").store(new BigDecimal("-12.34"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("12.3");
    }

    @Test
    void divisionNamesItsRoundingAndZeroDivisorIsASizeError() {
        Money hundred = Money.of("100.00", S5V2);
        assertThat(hundred.divide(new BigDecimal("3"), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("33.33");
        assertThat(PicNumber.of("S9(3)V99").quotient(new BigDecimal("2"), new BigDecimal("3"), CobolRounding.NEAREST_AWAY_FROM_ZERO).amount())
                .isEqualByComparingTo("0.67");
        assertThatThrownBy(() -> hundred.divide(BigDecimal.ZERO, CobolRounding.TRUNCATION)).isInstanceOf(SizeErrorException.class);
    }

    @Test
    void moneyArithmeticStoresIntoItsOwnPicture() {
        Money balance = Money.of("99999.99", S5V2);
        assertThat(balance.add(Money.of("0.02", S5V2), CobolRounding.TRUNCATION).amount()).isEqualByComparingTo("0.01");
        assertThat(balance.multiply(new BigDecimal("0.015"), CobolRounding.NEAREST_AWAY_FROM_ZERO).amount()).isEqualByComparingTo("1500.00");
        assertThatThrownBy(() -> new Money(new BigDecimal("1.5"), S5V2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Money.of("1.005", S5V2)).isInstanceOf(SizeErrorException.class);
    }
}
