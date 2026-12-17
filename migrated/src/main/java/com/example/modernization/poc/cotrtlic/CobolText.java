package com.example.modernization.poc.cotrtlic;

import com.example.modernization.shared.cobol.Pic;

/**
 * Character-level helpers for the COTRTLIC working storage: LOW-VALUES are kept as {@code '\u0000'}
 * so that the legacy distinction between "never moved" (LOW-VALUES) and "blank" (SPACES) survives.
 */
final class CobolText {
    private CobolText() {}

    static final char LOW = '\u0000';

    static String low(int n) {
        return String.valueOf(LOW).repeat(n);
    }

    static String spaces(int n) {
        return " ".repeat(n);
    }

    static String x(String value, int length) {
        return Pic.x(value, length);
    }

    static boolean isAllLow(String s) {
        return s != null && !s.isEmpty() && s.chars().allMatch(c -> c == LOW);
    }

    static boolean isAllSpaces(String s) {
        return s != null && s.chars().allMatch(c -> c == ' ');
    }

    static boolean isLowOrSpaces(String s) {
        return s == null || isAllLow(s) || isAllSpaces(s);
    }

    /** FUNCTION TRIM: removes leading and trailing spaces only (LOW-VALUES are kept). */
    static String trim(String s) {
        int b = 0;
        int e = s.length();
        while (b < e && s.charAt(b) == ' ') {
            b++;
        }
        while (e > b && s.charAt(e - 1) == ' ') {
            e--;
        }
        return s.substring(b, e);
    }

    /** FUNCTION UPPER-CASE: only the letters a-z change. */
    static String upper(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            sb.append(c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
        }
        return sb.toString();
    }

    /** IS NUMERIC on PIC X: every character is a digit. */
    static boolean isNumeric(String s) {
        return !s.isEmpty() && s.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    /** PIC ----9 (WS-DISP-SQLCODE): 5 positions, floating minus, at most 4 digits. */
    static String dispSqlcode(int sqlcode) {
        String digits = Long.toString(Math.abs((long) sqlcode) % 10000);
        String s = (sqlcode < 0 ? "-" : "") + digits;
        return " ".repeat(5 - s.length()) + s;
    }

    /** STRING ... DELIMITED BY SIZE INTO target: overwrites from position 1, keeps the rest. */
    static String overlay(String target, String text) {
        if (text.length() >= target.length()) {
            return text.substring(0, target.length());
        }
        return text + target.substring(text.length());
    }
}
