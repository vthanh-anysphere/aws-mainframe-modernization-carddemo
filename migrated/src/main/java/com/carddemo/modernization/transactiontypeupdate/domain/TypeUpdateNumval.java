package com.carddemo.modernization.transactiontypeupdate.domain;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FUNCTION TEST-NUMVAL and FUNCTION NUMVAL as COTRTUPC uses them on the code field (COTRTUPC.cbl:934-966, 835-837),
 * with the default decimal point. Accepted forms: {@code [sp][+|-][sp]number[sp]} or
 * {@code [sp]number[sp][+|-|CR|DB][sp]}, where number is {@code digits[.[digits]]} or {@code .digits}.
 */
public final class TypeUpdateNumval {

    private static final String NUMBER = "([0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)";
    private static final Pattern LEADING_SIGN = Pattern.compile(" *(?:([+-]) *)?" + NUMBER + " *");
    private static final Pattern TRAILING_SIGN = Pattern.compile(" *" + NUMBER + " *([+-]|[Cc][Rr]|[Dd][Bb])? *");

    private TypeUpdateNumval() {
    }

    /** TEST-NUMVAL(value) = 0. */
    public static boolean isValid(String value) {
        return parse(value).isPresent();
    }

    /** NUMVAL(value) of a value that passed {@link #isValid}. */
    public static BigDecimal value(String value) {
        return parse(value).orElseThrow(() -> new IllegalArgumentException("not a NUMVAL argument"));
    }

    private static Optional<BigDecimal> parse(String value) {
        Matcher lead = LEADING_SIGN.matcher(value);
        if (lead.matches()) {
            return Optional.of(signed(lead.group(2), "-".equals(lead.group(1))));
        }
        Matcher trail = TRAILING_SIGN.matcher(value);
        if (trail.matches()) {
            String sign = trail.group(2) == null ? "" : trail.group(2).toUpperCase(Locale.ROOT);
            return Optional.of(signed(trail.group(1), sign.equals("-") || sign.equals("CR") || sign.equals("DB")));
        }
        return Optional.empty();
    }

    private static BigDecimal signed(String number, boolean negative) {
        String digits = number.endsWith(".") ? number.substring(0, number.length() - 1) : number;
        BigDecimal v = new BigDecimal(digits.startsWith(".") ? "0" + digits : digits);
        return negative ? v.negate() : v;
    }
}
