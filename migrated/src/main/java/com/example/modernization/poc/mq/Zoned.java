package com.example.modernization.poc.mq;

import com.example.modernization.common.BusinessRule;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * PIC S9(n)V9(m) DISPLAY as text: n+m digits, no decimal point, sign overpunched on the last digit.
 * The overpunch characters are the ASCII rendering of the EBCDIC zoned bytes (X'C0'-X'C9' positive,
 * X'D0'-X'D9' negative), as in app/data/ASCII.
 */
final class Zoned {
    private static final String POSITIVE = "{ABCDEFGHI";
    private static final String NEGATIVE = "}JKLMNOPQR";

    private Zoned() {}

    /** MOVE of {@code value} to PIC S9(integerDigits)V9(scale): excess digits are truncated on both ends. */
    @BusinessRule("BR-COACCT01-005")
    static String signed(BigDecimal value, int integerDigits, int scale) {
        int width = integerDigits + scale;
        BigInteger unscaled = value.setScale(scale, RoundingMode.DOWN).unscaledValue();
        String digits = unscaled.abs().mod(BigInteger.TEN.pow(width)).toString();
        digits = "0".repeat(width - digits.length()) + digits;
        int last = digits.charAt(width - 1) - '0';
        char sign = unscaled.signum() < 0 ? NEGATIVE.charAt(last) : POSITIVE.charAt(last);
        return digits.substring(0, width - 1) + sign;
    }
}
