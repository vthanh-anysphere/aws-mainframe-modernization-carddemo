package com.example.modernization.poc.cotrtupc;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * COBOL intrinsic and MOVE semantics COTRTUPC relies on. Text is held as fixed-width Java strings
 * whose characters are the legacy bytes: {@code '\0'} is LOW-VALUES.
 */
final class Cobol {
    private Cobol() {}

    static final char LOW = '\0';

    static String spaces(int n) {
        return " ".repeat(n);
    }

    static String lowValues(int n) {
        return String.valueOf(LOW).repeat(n);
    }

    /** MOVE alphanumeric to PIC X(n): left-justified, space-padded, truncated. */
    static String x(String value, int n) {
        String v = value == null ? "" : value;
        return v.length() >= n ? v.substring(0, n) : v + spaces(n - v.length());
    }

    static boolean allChar(String s, char c) {
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) != c) {
                return false;
            }
        }
        return true;
    }

    static boolean isSpaces(String s) {
        return allChar(s, ' ');
    }

    static boolean isLowValues(String s) {
        return allChar(s, LOW);
    }

    /** FUNCTION TRIM: removes leading and trailing spaces only (not LOW-VALUES); all spaces gives length 0. */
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

    /** Alphanumeric comparison: the shorter operand is padded with spaces. */
    static boolean eq(String a, String b) {
        int n = Math.max(a.length(), b.length());
        return x(a, n).equals(x(b, n));
    }

    /** FUNCTION UPPER-CASE for the single-byte Latin letters. */
    static String upper(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append(c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
        }
        return sb.toString();
    }

    private static final Pattern NUMVAL_LEADING_SIGN =
            Pattern.compile("^ *(?:([+-]) *)?(\\d+(?:\\.\\d*)?|\\.\\d+) *$");
    private static final Pattern NUMVAL_TRAILING_SIGN =
            Pattern.compile("^ *(\\d+(?:\\.\\d*)?|\\.\\d+) *(\\+|-|CR|DB|cr|db)? *$");

    /** FUNCTION TEST-NUMVAL(x) = 0: x has one of the two NUMVAL formats (sign before or after, optional '.'). */
    static boolean testNumval(String s) {
        return NUMVAL_LEADING_SIGN.matcher(s).matches() || NUMVAL_TRAILING_SIGN.matcher(s).matches();
    }

    /** FUNCTION NUMVAL(x) for an argument that passed {@link #testNumval}. */
    static BigDecimal numval(String s) {
        Matcher m = NUMVAL_LEADING_SIGN.matcher(s);
        String number;
        String sign;
        if (m.matches()) {
            sign = m.group(1);
            number = m.group(2);
        } else {
            m = NUMVAL_TRAILING_SIGN.matcher(s);
            if (!m.matches()) {
                throw new IllegalArgumentException("NUMVAL argument not numeric: " + s);
            }
            number = m.group(1);
            sign = m.group(2);
        }
        if (number.endsWith(".")) {
            number = number.substring(0, number.length() - 1);
        }
        if (number.startsWith(".")) {
            number = "0" + number;
        }
        BigDecimal v = new BigDecimal(number);
        boolean negative = sign != null && (sign.equals("-") || sign.equalsIgnoreCase("CR") || sign.equalsIgnoreCase("DB"));
        return negative ? v.negate() : v;
    }

    /** COMPUTE PIC 9(2) = value: fraction truncated, sign dropped, high-order digits truncated. */
    static String nine2(BigDecimal value) {
        int n = value.abs().toBigInteger().mod(java.math.BigInteger.valueOf(100)).intValue();
        return n < 10 ? "0" + n : Integer.toString(n);
    }

    /** MOVE SQLCODE TO PIC ----9: five positions, floating minus, at most four digits. */
    static String dispSqlcode(int sqlcode) {
        String digits = Integer.toString(Math.abs(sqlcode) % 10000);
        String s = sqlcode < 0 ? "-" + digits : digits;
        return spaces(5 - s.length()) + s;
    }

    /**
     * SQLERRM OF SQLCA as a STRING sending item: the group SQLERRML (S9(4) COMP, two bytes, big-endian)
     * followed by SQLERRMC X(70).
     */
    static String sqlerrm(String sqlerrmc) {
        String mc = sqlerrmc == null ? "" : sqlerrmc;
        if (mc.length() > 70) {
            mc = mc.substring(0, 70);
        }
        int len = mc.length();
        return "" + (char) ((len >> 8) & 0xFF) + (char) (len & 0xFF) + x(mc, 70);
    }

    /**
     * STRING ... DELIMITED BY SIZE INTO target: overwrites from position 1, leaves the rest of the
     * target unchanged and stops silently at the target's end (no ON OVERFLOW clause).
     */
    static String stringInto(String target, String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            sb.append(p);
        }
        String s = sb.toString();
        if (s.length() >= target.length()) {
            return s.substring(0, target.length());
        }
        return s + target.substring(s.length());
    }
}
