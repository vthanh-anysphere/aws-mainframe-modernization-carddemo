package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * The alphanumeric semantics COTRTUPC relies on, on Java strings that hold one character per byte (LOW-VALUES is
 * {@code '\u0000'}): MOVE to a PIC X(n), comparison with space padding, FUNCTION TRIM / UPPER-CASE, and STRING ...
 * DELIMITED BY SIZE INTO without POINTER.
 */
public final class TypeUpdateText {

    public static final char LOW_VALUE = '\u0000';

    private TypeUpdateText() {
    }

    /** MOVE to PIC X(width): left-justified, padded with spaces, cut on the right. */
    public static String fit(String value, int width) {
        if (value.length() >= width) {
            return value.substring(0, width);
        }
        return value + " ".repeat(width - value.length());
    }

    public static String spaces(int width) {
        return " ".repeat(width);
    }

    public static String lowValues(int width) {
        return String.valueOf(LOW_VALUE).repeat(width);
    }

    public static boolean isAll(String value, char c) {
        for (int i = 0; i < value.length(); i++) {
            if (value.charAt(i) != c) {
                return false;
            }
        }
        return true;
    }

    public static boolean isLowValuesOrSpaces(String value) {
        return isAll(value, LOW_VALUE) || isAll(value, ' ');
    }

    /** FUNCTION TRIM: leading and trailing spaces only (LOW-VALUES are kept); all spaces give a zero-length value. */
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

    /** Alphanumeric comparison: the shorter operand is padded with spaces. */
    public static boolean equalsPadded(String a, String b) {
        int width = Math.max(a.length(), b.length());
        return fit(a, width).equals(fit(b, width));
    }

    /** FUNCTION UPPER-CASE: a-z become A-Z, every other character is unchanged. */
    public static String upper(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            sb.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return sb.toString();
    }

    /**
     * STRING parts DELIMITED BY SIZE INTO target: the parts are written from position 1 and stop at the end of the
     * target (overflow); positions after the last character written keep their previous content.
     */
    public static String stringInto(String target, String... parts) {
        String text = String.join("", parts);
        if (text.length() >= target.length()) {
            return text.substring(0, target.length());
        }
        return text + target.substring(text.length());
    }
}
