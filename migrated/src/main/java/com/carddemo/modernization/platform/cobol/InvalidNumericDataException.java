package com.carddemo.modernization.platform.cobol;

/**
 * Bytes that are not valid zoned or packed decimal data (the mainframe raises a data exception, S0C7).
 * Never map this to zero: the legacy job abends, so the migrated job stops too unless a rule says otherwise.
 */
public final class InvalidNumericDataException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public InvalidNumericDataException(String message) {
        super(message);
    }
}
