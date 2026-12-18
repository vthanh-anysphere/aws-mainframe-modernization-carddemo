package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.Intrinsics;

/** MOVE and comparison rules for PIC X items held as strings, one character per byte. */
public final class Alphanumeric {

    private Alphanumeric() {
    }

    public static String spaces(int length) {
        return " ".repeat(length);
    }

    public static String lowValues(int length) {
        return String.valueOf(ChangeAction.LOW_VALUE).repeat(length);
    }

    /** MOVE to PIC X(length): left-justified, space-filled, cut on the right. */
    public static String move(String value, int length) {
        return value.length() >= length ? value.substring(0, length) : value + spaces(length - value.length());
    }

    public static boolean isSpaces(String value) {
        return value.chars().allMatch(c -> c == ' ');
    }

    public static boolean isLowValues(String value) {
        return value.chars().allMatch(c -> c == ChangeAction.LOW_VALUE);
    }

    /** An alphanumeric comparison of unequal lengths pads the shorter operand with spaces. */
    public static boolean equalPadded(String left, String right) {
        int length = Math.max(left.length(), right.length());
        return move(left, length).equals(move(right, length));
    }

    /** {@code value = '*' OR value = SPACES}: the literal is padded, so only '*' in the first position counts. */
    public static boolean isStarOrSpaces(String value) {
        return equalPadded(value, "*") || isSpaces(value);
    }

    /** {@code MOVE FUNCTION TRIM(value) TO field}. */
    public static String moveTrimmed(String value, int length) {
        return move(Intrinsics.trim(value), length);
    }
}
