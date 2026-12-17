package com.example.modernization.shared.cobol;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/**
 * COBOL DISPLAY field helpers: fixed-width alphanumerics and zoned decimals with a trailing
 * overpunched sign, as stored in the ASCII copies of CardDemo's files
 * ('{' = +0, 'A'..'I' = +1..+9, '}' = -0, 'J'..'R' = -1..-9).
 */
public final class Pic {
    private Pic() {}

    /** PIC X(n): left-justified, blank-padded, truncated on the right. */
    public static String x(String value, int length) {
        String v = value == null ? "" : value;
        if (v.length() >= length) {
            return v.substring(0, length);
        }
        return v + " ".repeat(length - v.length());
    }

    /** PIC 9(n) unsigned: drops the sign and high-order digits, zero-padded. */
    public static String nine(long value, int length) {
        String digits = Long.toString(Math.abs(value));
        if (digits.length() > length) {
            digits = digits.substring(digits.length() - length);
        }
        return "0".repeat(length - digits.length()) + digits;
    }

    /** Decodes PIC S9(i)V9(scale) DISPLAY with a trailing overpunch sign. */
    public static BigDecimal decodeSignedZoned(String field, int scale) {
        if (field == null || field.isEmpty()) {
            throw new IllegalArgumentException("empty zoned field");
        }
        char last = field.charAt(field.length() - 1);
        int digit;
        boolean negative;
        if (last >= '0' && last <= '9') {
            digit = last - '0';
            negative = false;
        } else if (last == '{') {
            digit = 0;
            negative = false;
        } else if (last >= 'A' && last <= 'I') {
            digit = last - 'A' + 1;
            negative = false;
        } else if (last == '}') {
            digit = 0;
            negative = true;
        } else if (last >= 'J' && last <= 'R') {
            digit = last - 'J' + 1;
            negative = true;
        } else {
            throw new IllegalArgumentException("invalid overpunch sign '" + last + "' in " + field);
        }
        String head = field.substring(0, field.length() - 1);
        for (int i = 0; i < head.length(); i++) {
            if (!Character.isDigit(head.charAt(i))) {
                throw new IllegalArgumentException("non-digit in zoned field: " + field);
            }
        }
        BigInteger unscaled = new BigInteger(head + digit);
        if (negative) {
            unscaled = unscaled.negate();
        }
        return new BigDecimal(unscaled, scale);
    }

    /** Encodes PIC S9(i)V9(scale) DISPLAY with a trailing overpunch sign (truncating like a COBOL MOVE). */
    public static String encodeSignedZoned(BigDecimal value, int totalDigits, int scale) {
        BigDecimal scaled = value.setScale(scale, RoundingMode.DOWN);
        boolean negative = scaled.signum() < 0;
        String digits = scaled.unscaledValue().abs().toString();
        if (digits.length() > totalDigits) {
            digits = digits.substring(digits.length() - totalDigits);
        }
        digits = "0".repeat(totalDigits - digits.length()) + digits;
        int last = digits.charAt(totalDigits - 1) - '0';
        char sign;
        if (negative) {
            sign = last == 0 ? '}' : (char) ('J' + last - 1);
        } else {
            sign = last == 0 ? '{' : (char) ('A' + last - 1);
        }
        return digits.substring(0, totalDigits - 1) + sign;
    }
}
