package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * WS-RETURN-MSG PIC X(75) (COTRTUPC.cbl:167-196). The program uses its 88-level values as flags: later decisions
 * test the text, so a STRING that overwrites a flag value also clears the flag (BR-COTRTUPC-032).
 */
public record ReturnMessage(String text) {

    public static final int LENGTH = 75;

    public static final String INVALID_KEY = "Invalid Key pressed. ";
    public static final String RECORD_NOT_FOUND = "No record found for this key in database";
    public static final String NO_SEARCH_CRITERIA_RECEIVED = "No input received";
    public static final String NO_CHANGES_DETECTED = "No change detected with respect to values fetched.";
    public static final String COULD_NOT_LOCK_REC_FOR_UPDATE = "Could not lock record for update";
    public static final String DATA_WAS_CHANGED_BEFORE_UPDATE = "Record changed by some one else. Please review";
    public static final String UPDATE_WAS_CANCELLED = "Update was cancelled";
    public static final String TABLE_UPDATE_FAILED = "Update of record failed";
    public static final String RECORD_DELETE_FAILED = "Delete of record failed";
    public static final String DELETE_WAS_CANCELLED = "Delete was cancelled";
    public static final String INVALID_KEY_PRESSED = "Invalid key pressed";

    public ReturnMessage {
        if (text.length() != LENGTH) {
            throw new IllegalArgumentException("WS-RETURN-MSG is X(75)");
        }
    }

    /** SET WS-RETURN-MSG-OFF TO TRUE. */
    public static ReturnMessage off() {
        return new ReturnMessage(Alphanumeric.spaces(LENGTH));
    }

    public boolean isOff() {
        return Alphanumeric.isSpaces(text);
    }

    /** SET condition TO TRUE: the condition's VALUE moved to the whole field. */
    public static ReturnMessage of(String conditionValue) {
        return new ReturnMessage(Alphanumeric.move(conditionValue, LENGTH));
    }

    public boolean is(String conditionValue) {
        return text.equals(Alphanumeric.move(conditionValue, LENGTH));
    }

    /**
     * {@code STRING ... DELIMITED BY SIZE INTO WS-RETURN-MSG} without POINTER or ON OVERFLOW: the parts are written from
     * position 1 and cut at 75 characters; positions after the last one written keep their earlier content.
     */
    @BusinessRule("BR-COTRTUPC-042")
    public ReturnMessage string(String... parts) {
        String written = String.join("", parts);
        if (written.length() >= LENGTH) {
            return new ReturnMessage(written.substring(0, LENGTH));
        }
        return new ReturnMessage(written + text.substring(written.length()));
    }
}
