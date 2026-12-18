package com.example.carddemo.platform.cobol;

import java.math.BigDecimal;

/**
 * Intrinsic functions with COBOL's rules rather than Java's look-alikes: {@code TRIM} removes spaces only (not tabs
 * or LOW-VALUES, unlike {@link String#strip}), {@code UPPER-CASE} changes only a-z (not accented letters, unlike
 * {@link String#toUpperCase}), and {@code NUMVAL}/{@code TEST-NUMVAL} accept the NUMVAL argument format:
 * {@code [sp][+|-][sp]digits[.digits][sp]} or {@code [sp]digits[.digits][sp][+|-|CR|DB][sp]}, at least one digit,
 * one decimal point (DECIMAL-POINT IS COMMA is not supported).
 */
public final class Intrinsics {

    private Intrinsics() {
    }

    /**
     * {@code FUNCTION TRIM}: leading and trailing spaces removed. An all-space argument gives a zero-length result,
     * which is what edit routines of the form {@code LENGTH(TRIM(x)) = 0} rely on.
     */
    public static String trim(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == ' ') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == ' ') {
            end--;
        }
        return value.substring(start, end);
    }

    /** {@code FUNCTION UPPER-CASE} on single-byte text: a-z become A-Z, every other character is unchanged. */
    public static String upperCase(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return out.toString();
    }

    /**
     * {@code FUNCTION TEST-NUMVAL}: 0 when the argument is a valid NUMVAL argument, otherwise the 1-based position
     * of the first character that breaks the format, or length + 1 when the argument ends too early.
     */
    public static int testNumval(String value) {
        return parse(value).errorPosition();
    }

    /** {@code FUNCTION NUMVAL}; an argument that fails {@link #testNumval} raises {@link InvalidNumericDataException}. */
    public static BigDecimal numval(String value) {
        Parsed p = parse(value);
        if (p.errorPosition() != 0) {
            throw new InvalidNumericDataException("not a NUMVAL argument at position " + p.errorPosition() + ": '" + value + "'");
        }
        BigDecimal magnitude = new BigDecimal(p.digits().startsWith(".") ? "0" + p.digits() : p.digits());
        return p.negative() ? magnitude.negate() : magnitude;
    }

    private record Parsed(int errorPosition, String digits, boolean negative) {
    }

    private static Parsed parse(String value) {
        int n = value.length();
        int i = skipSpaces(value, 0);
        boolean leadingSign = false;
        boolean negative = false;
        if (i < n && (value.charAt(i) == '+' || value.charAt(i) == '-')) {
            leadingSign = true;
            negative = value.charAt(i) == '-';
            i = skipSpaces(value, i + 1);
        }
        StringBuilder digits = new StringBuilder();
        int digitCount = 0;
        boolean point = false;
        while (i < n) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') {
                digitCount++;
            } else if (c == '.' && !point) {
                point = true;
            } else {
                break;
            }
            digits.append(c);
            i++;
        }
        if (digitCount == 0) {
            return invalid(i < n ? i + 1 : n + 1);
        }
        i = skipSpaces(value, i);
        if (!leadingSign && i < n) {
            char c = value.charAt(i);
            if (c == '+' || c == '-') {
                negative = c == '-';
                i = skipSpaces(value, i + 1);
            } else if (value.regionMatches(true, i, "CR", 0, 2) || value.regionMatches(true, i, "DB", 0, 2)) {
                negative = true;
                i = skipSpaces(value, i + 2);
            } else {
                return invalid(i + 1);
            }
        }
        if (i != n) {
            return invalid(i + 1);
        }
        String text = digits.toString();
        return new Parsed(0, text.endsWith(".") ? text.substring(0, text.length() - 1) : text, negative);
    }

    private static Parsed invalid(int position) {
        return new Parsed(position, "", false);
    }

    private static int skipSpaces(String value, int from) {
        int i = from;
        while (i < value.length() && value.charAt(i) == ' ') {
            i++;
        }
        return i;
    }
}
