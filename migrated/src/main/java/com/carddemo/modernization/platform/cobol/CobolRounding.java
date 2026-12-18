package com.carddemo.modernization.platform.cobol;

import java.math.RoundingMode;

/**
 * How a result is fitted to the scale of its receiving field. There is no default: every store names
 * the mode the legacy statement used.
 *
 * <ul>
 *   <li>No {@code ROUNDED} phrase: {@link #TRUNCATION}.</li>
 *   <li>{@code ROUNDED} with no {@code MODE} (the classic behaviour): {@link #NEAREST_AWAY_FROM_ZERO}.</li>
 *   <li>{@code ROUNDED MODE IS ...} (COBOL 2014): the constant of the same name.</li>
 * </ul>
 *
 * Confirm the compiler's behaviour against golden output before relying on a mode other than the first two.
 */
public enum CobolRounding {
    TRUNCATION(RoundingMode.DOWN),
    NEAREST_AWAY_FROM_ZERO(RoundingMode.HALF_UP),
    NEAREST_EVEN(RoundingMode.HALF_EVEN),
    NEAREST_TOWARD_ZERO(RoundingMode.HALF_DOWN),
    AWAY_FROM_ZERO(RoundingMode.UP),
    TOWARD_GREATER(RoundingMode.CEILING),
    TOWARD_LESSER(RoundingMode.FLOOR),
    /** {@code ROUNDED MODE IS PROHIBITED}: any digit lost at the receiving scale is a size error. */
    PROHIBITED(RoundingMode.UNNECESSARY);

    private final RoundingMode mode;

    CobolRounding(RoundingMode mode) {
        this.mode = mode;
    }

    public RoundingMode mode() {
        return mode;
    }
}
