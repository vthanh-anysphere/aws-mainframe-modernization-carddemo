package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;

/**
 * A one-byte switch whose 88-levels are 'Y' and LOW-VALUES. INITIALIZE leaves a space in it, which is neither, so
 * the three states are kept apart: several legacy conditions test only one of the two 88-levels.
 */
public enum Indicator {
    /** A space, as INITIALIZE leaves the item. */
    UNSET(Alphanumeric.SPACE),
    /** LOW-VALUES. */
    NO(Alphanumeric.LOW_VALUE),
    /** 'Y'. */
    YES('Y');

    private final char code;

    Indicator(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }

    public static Indicator of(char code) {
        for (Indicator i : values()) {
            if (i.code == code) {
                return i;
            }
        }
        throw new IllegalArgumentException("not a value of a Y/LOW-VALUES switch: " + (int) code);
    }
}
