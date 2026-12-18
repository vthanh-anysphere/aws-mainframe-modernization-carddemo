package com.example.carddemo.poc.dateinquiry.application;

/**
 * 8000-TERMINATION performs itself again when a close fails, without clearing the open flags (CODATE01.cbl:442-523).
 * One restart is reproduced; a failure during the restart would recurse without limit in the legacy program
 * (a recursive PERFORM, undefined in COBOL), so it stops here instead (BR-CODATE01-011, open question).
 */
public final class ShutdownRestartException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    ShutdownRestartException(String errorDisplay) {
        super("8000-TERMINATION failed again while restarting; last MQ-ERR-DISPLAY: " + errorDisplay);
    }
}
