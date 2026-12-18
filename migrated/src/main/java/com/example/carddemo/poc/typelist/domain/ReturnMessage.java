package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * WS-RETURN-MSG PIC X(75) (COTRTLIC.cbl:249-262), the screen's error line. Some messages overwrite whatever is
 * there (MOVE, SET of an 88-level); others are only set when the line is still empty (IF WS-RETURN-MSG-OFF).
 */
@BusinessRule("BR-COTRTLIC-035")
public record ReturnMessage(String text) {

    public static final int LENGTH = 75;

    public static final String EXIT_MESSAGE = "PF03 pressed. Exiting";
    public static final String NO_RECORDS_FOUND = "No records found for this search condition.";
    public static final String NO_MORE_RECORDS = "No more pages for these search conditions";
    public static final String MORE_THAN_1_ACTION = "Please select only 1 action";
    public static final String INVALID_ACTION_CODE = "Action code selected is invalid";
    public static final String NO_CHANGES_DETECTED = "No change detected with respect to database values.";
    /** COTRTLIC.cbl:1116. */
    public static final String TYPE_FILTER_NOT_NUMERIC = "TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER";
    /** COTRTLIC.cbl:1264. */
    public static final String NO_RECORDS_FOR_FILTERS = "No Records found for these filter conditions";
    /** COTRTLIC.cbl:1534. */
    public static final String NO_PREVIOUS_PAGES = "No previous pages to display";
    /** COTRTLIC.cbl:1539. */
    public static final String NO_MORE_PAGES = "No more pages to display";

    public ReturnMessage {
        if (text.length() != LENGTH) {
            throw new IllegalArgumentException("WS-RETURN-MSG is X(75)");
        }
    }

    /** SET WS-RETURN-MSG-OFF TO TRUE. */
    public static ReturnMessage off() {
        return new ReturnMessage(Alphanumeric.spaces(LENGTH));
    }

    /** WS-RETURN-MSG-OFF VALUE SPACES. */
    public boolean isOff() {
        return Alphanumeric.isSpaces(text);
    }

    /** MOVE literal TO WS-RETURN-MSG, or SET of one of its 88-levels. */
    public ReturnMessage overwrite(String message) {
        return new ReturnMessage(Alphanumeric.move(message, LENGTH));
    }

    /** IF WS-RETURN-MSG-OFF ... END-IF around a STRING or MOVE into the line. */
    public ReturnMessage ifOff(String message) {
        return isOff() ? overwrite(message) : this;
    }

    public boolean is(String message) {
        return Alphanumeric.equal(text, message);
    }
}
