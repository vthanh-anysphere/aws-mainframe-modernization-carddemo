package com.example.modernization.common;

/** Helpers for COBOL alphanumeric and numeric-edited semantics. */
public final class Cobol {
    private Cobol() {}

    /** MOVE to PIC X(n): truncate on the right or pad with spaces. */
    public static String pic(String value, int length) {
        String v = value == null ? "" : value;
        if (v.length() >= length) {
            return v.substring(0, length);
        }
        return v + " ".repeat(length - v.length());
    }

    /**
     * MOVE of an integer to an edited picture of floating minus signs ending in one 9,
     * such as {@code ----9} (width 5): leading zeros become spaces, a minus sign floats
     * left of the first digit, and the value is truncated to the low-order digits that fit.
     */
    public static String floatingMinus(long value, int width) {
        int digitPositions = width - 1;
        String digits = Long.toString(Math.abs(value));
        if (digits.length() > digitPositions) {
            digits = digits.substring(digits.length() - digitPositions);
            digits = digits.replaceFirst("^0+(?=\\d)", "");
        }
        String body = (value < 0 ? "-" : "") + digits;
        return " ".repeat(Math.max(0, width - body.length())) + body;
    }

    /** STRING ... DELIMITED BY SIZE INTO target, without POINTER: overwrite from position 1, keep the rest. */
    public static String stringInto(String target, String text) {
        int len = target.length();
        String t = text.length() > len ? text.substring(0, len) : text;
        return t + target.substring(t.length());
    }
}
