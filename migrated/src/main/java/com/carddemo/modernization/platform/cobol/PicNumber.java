package com.carddemo.modernization.platform.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A numeric PICTURE ({@code S9(7)V99}, {@code 9(5)}, {@code SV999}): integer digits, decimal digits and sign.
 *
 * <p>{@link #store} is what happens when COBOL moves or computes a value into a field of this picture: the value
 * is fitted to the scale with the statement's rounding, an unsigned field keeps the absolute value, and digits
 * beyond the integer part are cut off on the left without any error. {@link #storeOnSizeError} is the same
 * statement with an {@code ON SIZE ERROR} phrase: it throws instead of cutting digits off.
 */
public record PicNumber(int integerDigits, int scale, boolean signed) {

    private static final Pattern PICTURE = Pattern.compile("(S?)((?:9(?:\\(\\d+\\))?)*)(?:V((?:9(?:\\(\\d+\\))?)*))?");
    private static final Pattern REPEAT = Pattern.compile("9(?:\\((\\d+)\\))?");

    public PicNumber {
        if (integerDigits < 0 || scale < 0 || integerDigits + scale == 0 || integerDigits + scale > 38) {
            throw new IllegalArgumentException("a numeric picture has 1 to 38 digits: " + integerDigits + "+" + scale);
        }
    }

    /** Parses {@code S9(7)V99}-style pictures. P (scaling) and edited symbols are not numeric pictures. */
    public static PicNumber of(String picture) {
        String pic = picture.replace(" ", "").toUpperCase(Locale.ROOT);
        Matcher m = PICTURE.matcher(pic);
        if (!m.matches()) {
            throw new IllegalArgumentException("not a plain numeric picture: " + picture);
        }
        return new PicNumber(count(m.group(2)), count(m.group(3)), !m.group(1).isEmpty());
    }

    public static PicNumber unsigned(int integerDigits, int scale) {
        return new PicNumber(integerDigits, scale, false);
    }

    public static PicNumber signed(int integerDigits, int scale) {
        return new PicNumber(integerDigits, scale, true);
    }

    public int digits() {
        return integerDigits + scale;
    }

    /** MOVE or arithmetic result without ON SIZE ERROR: round, drop the sign if unsigned, truncate on the left. */
    public Money store(BigDecimal value, CobolRounding rounding) {
        BigDecimal fitted = fitScale(value, rounding);
        if (!signed) {
            fitted = fitted.abs();
        }
        BigInteger unscaled = fitted.unscaledValue();
        BigInteger limit = BigInteger.TEN.pow(digits());
        BigInteger kept = unscaled.abs().mod(limit);
        return new Money(new BigDecimal(unscaled.signum() < 0 ? kept.negate() : kept, scale), this);
    }

    /** Arithmetic with ON SIZE ERROR: throws {@link SizeErrorException} when the rounded value does not fit. */
    public Money storeOnSizeError(BigDecimal value, CobolRounding rounding) {
        BigDecimal fitted = fitScale(value, rounding);
        if (!signed) {
            fitted = fitted.abs();
        }
        if (!fits(fitted)) {
            throw new SizeErrorException(fitted.toPlainString() + " does not fit " + this);
        }
        return new Money(fitted, this);
    }

    /**
     * {@code DIVIDE divisor INTO dividend GIVING this [ROUNDED]}: the exact quotient fitted to this picture. A zero
     * divisor is the size error condition, with or without an ON SIZE ERROR phrase.
     */
    public Money quotient(BigDecimal dividend, BigDecimal divisor, CobolRounding rounding) {
        if (divisor.signum() == 0) {
            throw new SizeErrorException("division by zero into " + this);
        }
        try {
            return store(dividend.divide(divisor, scale, rounding.mode()), CobolRounding.TRUNCATION);
        } catch (ArithmeticException e) {
            throw new SizeErrorException("ROUNDED MODE IS PROHIBITED would lose digits of " + dividend.toPlainString() + " / " + divisor.toPlainString());
        }
    }

    public boolean fits(BigDecimal value) {
        return value.scale() <= scale
                && (signed || value.signum() >= 0)
                && value.setScale(scale).unscaledValue().abs().compareTo(BigInteger.TEN.pow(digits())) < 0;
    }

    private BigDecimal fitScale(BigDecimal value, CobolRounding rounding) {
        try {
            return value.setScale(scale, rounding.mode());
        } catch (ArithmeticException e) {
            throw new SizeErrorException("ROUNDED MODE IS PROHIBITED would lose digits of " + value.toPlainString() + " in " + this);
        }
    }

    private static int count(String nines) {
        if (nines == null || nines.isEmpty()) {
            return 0;
        }
        int n = 0;
        Matcher m = REPEAT.matcher(nines);
        while (m.find()) {
            n += m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
        }
        return n;
    }

    @Override
    public String toString() {
        return (signed ? "S" : "") + "9(" + integerDigits + ")" + (scale > 0 ? "V9(" + scale + ")" : "");
    }
}
