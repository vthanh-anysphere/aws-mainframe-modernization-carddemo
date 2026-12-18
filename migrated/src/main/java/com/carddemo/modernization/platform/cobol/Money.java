package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * An exact decimal held in a numeric field of a known picture. Every operation that produces a new value names
 * the receiving picture and the rounding of the legacy statement, so no scale or rounding mode is ever implied.
 *
 * <pre>{@code
 * ADD WS-FEE TO WS-BALANCE                 -> balance.add(fee, CobolRounding.TRUNCATION)
 * COMPUTE WS-INT ROUNDED = WS-BAL * WS-RATE -> INT_PIC.store(bal.amount().multiply(rate), NEAREST_AWAY_FROM_ZERO)
 * }</pre>
 */
public record Money(BigDecimal amount, PicNumber pic) implements Comparable<Money> {

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(pic, "pic");
        if (amount.scale() != pic.scale() || !pic.fits(amount)) {
            throw new IllegalArgumentException(amount.toPlainString() + " is not a value of " + pic + "; use PicNumber.store");
        }
    }

    public static Money zero(PicNumber pic) {
        return new Money(BigDecimal.ZERO.setScale(pic.scale()), pic);
    }

    /** Parses a decimal string exactly (for configuration and test data), failing when it does not fit. */
    public static Money of(String value, PicNumber pic) {
        return pic.storeOnSizeError(new BigDecimal(value), CobolRounding.PROHIBITED);
    }

    /** {@code ADD other TO this}: the result is stored in this field's picture. */
    public Money add(Money other, CobolRounding rounding) {
        return pic.store(amount.add(other.amount), rounding);
    }

    /** {@code SUBTRACT other FROM this}. */
    public Money subtract(Money other, CobolRounding rounding) {
        return pic.store(amount.subtract(other.amount), rounding);
    }

    /** {@code MULTIPLY factor BY this}. */
    public Money multiply(BigDecimal factor, CobolRounding rounding) {
        return pic.store(amount.multiply(factor), rounding);
    }

    /** {@code DIVIDE divisor INTO this}. */
    public Money divide(BigDecimal divisor, CobolRounding rounding) {
        return pic.quotient(amount, divisor, rounding);
    }

    /** {@code MOVE this TO target}: the target picture's truncation and sign rules apply. */
    public Money moveTo(PicNumber target) {
        return target.store(amount, CobolRounding.TRUNCATION);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public Money max(Money other) {
        return compareTo(other) >= 0 ? this : other;
    }

    public Money min(Money other) {
        return compareTo(other) <= 0 ? this : other;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
