package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.EditedPicture;
import java.math.BigDecimal;

/**
 * WS-RETURN-MSG PIC X(75) and WS-LONG-MSG PIC X(800) (COTRTLIC.cbl:235, 249). Both start as spaces in every task
 * (INITIALIZE WS-MISC-STORAGE, line 500). Some messages are written unconditionally, most only while the
 * return message is still spaces (88 WS-RETURN-MSG-OFF): the caller chooses {@link #move} or {@link #moveIfOff}.
 */
public record TypeListMessageArea(String returnMsg, String longMsg) {

    public static final int RETURN_LENGTH = 75;
    public static final int LONG_LENGTH = 800;
    /** WS-DB2-CURRENT-ACTION PIC X(72) (CSDB2RWY.cpy:28). */
    static final int ACTION_LENGTH = 72;
    /** WS-DSNTIAC-FMTD-TEXT, 10 lines of 72 (CSDB2RWY.cpy:37-41). */
    static final int FORMATTED_TEXT_LENGTH = 720;
    /** WS-DISP-SQLCODE PIC ----9 (CSDB2RWY.cpy:22). */
    static final EditedPicture SQLCODE_PIC = EditedPicture.of("----9");

    public TypeListMessageArea {
        if (returnMsg == null || returnMsg.length() != RETURN_LENGTH || longMsg == null || longMsg.length() != LONG_LENGTH) {
            throw new IllegalArgumentException("message areas are 75 and 800 characters");
        }
    }

    public static TypeListMessageArea initial() {
        return new TypeListMessageArea(" ".repeat(RETURN_LENGTH), " ".repeat(LONG_LENGTH));
    }

    /** 88 WS-RETURN-MSG-OFF VALUE SPACES. */
    public boolean isOff() {
        return TypeListText.isSpaces(returnMsg);
    }

    public boolean is(String message) {
        return returnMsg.equals(TypeListText.pad(message, RETURN_LENGTH));
    }

    /** MOVE or SET of an 88-level: always overwrites. */
    public TypeListMessageArea move(String message) {
        return new TypeListMessageArea(TypeListText.pad(message, RETURN_LENGTH), longMsg);
    }

    /** {@code IF WS-RETURN-MSG-OFF} then set: the first message of the interaction wins. */
    public TypeListMessageArea moveIfOff(String message) {
        return isOff() ? move(message) : this;
    }

    /**
     * 9999-FORMAT-DB2-MESSAGE (CSDB2RPY.cpy:53-85): STRING TRIM(action) ' SQLCODE:' WS-DISP-SQLCODE ' ' formatted
     * text DELIMITED BY SIZE INTO WS-LONG-MSG, which is not cleared first, then MOVE WS-LONG-MSG TO WS-RETURN-MSG,
     * which keeps its first 75 characters.
     */
    @BusinessRule("BR-COTRTLIC-026")
    public TypeListMessageArea db2(String action, TypeListSqlStatus status) {
        String built = TypeListText.trim(TypeListText.pad(action, ACTION_LENGTH)) + " SQLCODE:" + sqlcodeText(status.sqlcode()) + " "
                + TypeListText.pad(status.text(), FORMATTED_TEXT_LENGTH);
        String written = built.length() > LONG_LENGTH ? built.substring(0, LONG_LENGTH) : built;
        String newLong = written + longMsg.substring(written.length());
        return new TypeListMessageArea(newLong.substring(0, RETURN_LENGTH), newLong);
    }

    /** The {@code IF WS-RETURN-MSG-OFF} guard most callers of 9999 put around it. */
    public TypeListMessageArea db2IfOff(String action, TypeListSqlStatus status) {
        return isOff() ? db2(action, status) : this;
    }

    /** MOVE SQLCODE TO WS-DISP-SQLCODE: floating minus, high-order digits beyond four are lost. */
    static String sqlcodeText(int sqlcode) {
        return SQLCODE_PIC.format(BigDecimal.valueOf(sqlcode));
    }
}
