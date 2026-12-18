package com.carddemo.modernization.platform.cobol;

/**
 * The {@code ON SIZE ERROR} condition: the result does not fit the receiving field, a divisor is zero, or
 * {@code ROUNDED MODE IS PROHIBITED} would lose digits. The receiving field keeps its old value, as in COBOL.
 */
public final class SizeErrorException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public SizeErrorException(String message) {
        super(message);
    }
}
