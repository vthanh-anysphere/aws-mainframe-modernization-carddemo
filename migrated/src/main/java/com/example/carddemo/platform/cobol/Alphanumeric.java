package com.example.carddemo.platform.cobol;

/**
 * {@code PIC X} items, figurative constants and the alphanumeric intrinsic functions with their COBOL meaning,
 * which differs from Java's in ways that change output:
 * <ul>
 *   <li>FUNCTION TRIM removes leading and trailing spaces only; {@link String#trim()} also strips LOW-VALUES.</li>
 *   <li>A MOVE to {@code PIC X(n)} left-justifies, pads with spaces and cuts on the right.</li>
 *   <li>A comparison of two alphanumeric operands pads the shorter one with spaces.</li>
 *   <li>LOW-VALUES is the character U+0000 (X'00' in both ASCII and EBCDIC).</li>
 * </ul>
 * FUNCTION TRIM of an all-space argument is the zero-length string here; confirm against the compiler when a
 * golden run shows otherwise.
 */
public final class Alphanumeric {

    public static final char LOW_VALUE = (char) 0;
    public static final char SPACE = ' ';

    private Alphanumeric() {
    }

    public static String spaces(int length) {
        return String.valueOf(SPACE).repeat(length);
    }

    public static String lowValues(int length) {
        return String.valueOf(LOW_VALUE).repeat(length);
    }

    /** {@code MOVE value TO item} where item is {@code PIC X(length)}. */
    public static String move(String value, int length) {
        if (value.length() >= length) {
            return value.substring(0, length);
        }
        return value + spaces(length - value.length());
    }

    /** FUNCTION TRIM: leading and trailing spaces only. */
    public static String trim(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == SPACE) {
            start++;
        }
        while (end > start && value.charAt(end - 1) == SPACE) {
            end--;
        }
        return value.substring(start, end);
    }

    /** {@code item = SPACES}. */
    public static boolean isSpaces(String value) {
        return value.chars().allMatch(c -> c == SPACE);
    }

    /** {@code item = LOW-VALUES}. */
    public static boolean isLowValues(String value) {
        return value.chars().allMatch(c -> c == LOW_VALUE);
    }

    /** {@code item = ZEROS} for an alphanumeric item. */
    public static boolean isZeros(String value) {
        return value.chars().allMatch(c -> c == '0');
    }

    /** {@code a = b} for two alphanumeric operands: the shorter is padded with spaces. */
    public static boolean equal(String a, String b) {
        int length = Math.max(a.length(), b.length());
        return move(a, length).equals(move(b, length));
    }

    /** FUNCTION UPPER-CASE: only the letters a to z change. */
    public static String upperCase(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            out.append(c >= 'a' && c <= 'z' ? (char) (c - 'a' + 'A') : c);
        }
        return out.toString();
    }

    /** Class condition {@code item IS NUMERIC} on an alphanumeric item: every character is a digit. */
    public static boolean isNumeric(String value) {
        return !value.isEmpty() && value.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** {@code INSPECT item CONVERTING from TO to}: the first occurrence of a character in {@code from} wins. */
    public static String convert(String value, String from, String to) {
        if (from.length() != to.length()) {
            throw new IllegalArgumentException("CONVERTING operands differ in length: " + from.length() + " and " + to.length());
        }
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            int at = from.indexOf(value.charAt(i));
            out.append(at < 0 ? value.charAt(i) : to.charAt(at));
        }
        return out.toString();
    }
}
