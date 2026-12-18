package com.carddemo.modernization.transactiontypelist.domain;

/**
 * PIC X semantics COTRTLIC relies on. Fields are fixed-width strings; LOW-VALUES is {@code '\u0000'} so that a
 * field the program never filled stays distinguishable from one holding spaces, as the legacy tests do
 * (for example {@code WS-CA-EACH-ROW-OUT(I) EQUAL LOW-VALUES}, COTRTLIC.cbl:1339).
 */
public final class TypeListText {

    public static final char LOW_VALUE = '\u0000';

    private TypeListText() {
    }

    /** MOVE alphanumeric to PIC X(n): left-justified, space-padded, truncated on the right. */
    public static String pad(String value, int length) {
        String v = value == null ? "" : value;
        if (v.length() >= length) {
            return v.substring(0, length);
        }
        return v + " ".repeat(length - v.length());
    }

    public static String lowValues(int length) {
        return String.valueOf(LOW_VALUE).repeat(length);
    }

    public static boolean isLowValues(String value) {
        return value.chars().allMatch(c -> c == LOW_VALUE);
    }

    public static boolean isSpaces(String value) {
        return value.chars().allMatch(c -> c == ' ');
    }

    /** FUNCTION TRIM on an alphanumeric item: leading and trailing spaces only; all spaces gives length 0. */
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

    /** FUNCTION UPPER-CASE, limited to the letters a-z so the length never changes. */
    public static String upper(String value) {
        StringBuilder b = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            b.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return b.toString();
    }

    /** Class test {@code IS NUMERIC} on a PIC X item: every character a digit 0-9. */
    public static boolean isNumeric(String value) {
        return !value.isEmpty() && value.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** INSPECT ... TALLYING FOR ALL of a one-character value. */
    public static int count(String value, char c) {
        return (int) value.chars().filter(x -> x == c).count();
    }
}
