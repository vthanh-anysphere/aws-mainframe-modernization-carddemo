package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.EditedPicture;
import com.example.carddemo.platform.cobol.PicNumber;
import java.math.BigDecimal;

/**
 * WS-LONG-MSG PIC X(800) as 9999-FORMAT-DB2-MESSAGE builds it (CSDB2RPY.cpy:53-85): the trimmed action, ' SQLCODE:',
 * the SQLCODE edited through WS-DISP-SQLCODE PIC ----9, a space and the 720-byte DSNTIAC text, cut at 800 bytes.
 */
public record Db2ErrorMessage(String longText) {

    public static final int LENGTH = 800;
    /** WS-DSNTIAC-FMTD-TEXT: 10 lines of PIC X(72) (CSDB2RWY.cpy). */
    public static final int FORMATTED_LENGTH = 720;
    /** WS-DB2-CURRENT-ACTION PIC X(72). */
    private static final int ACTION_LENGTH = 72;
    /** WS-DISP-SQLCODE PIC ----9. */
    private static final EditedPicture SQLCODE = EditedPicture.of("----9");
    /** WS-DSNTIAC-ERR-CD PIC 9(02), set by COMPUTE from RETURN-CODE. */
    private static final PicNumber RETURN_CODE = PicNumber.of("9(2)");
    private static final EditedPicture RETURN_CODE_DISPLAY = EditedPicture.of("99");
    /** 'DSNTIAC CD: ' moved into WS-DSNTIAC-ERR-MSG PIC X(10) keeps 'DSNTIAC CD'. */
    private static final int ERR_MSG_LENGTH = 10;

    public Db2ErrorMessage {
        if (longText.length() != LENGTH) {
            throw new IllegalArgumentException("WS-LONG-MSG is X(800)");
        }
    }

    /** WS-LONG-MSG after INITIALIZE WS-MISC-STORAGE. */
    public static Db2ErrorMessage initial() {
        return new Db2ErrorMessage(Alphanumeric.spaces(LENGTH));
    }

    /**
     * STRING ... DELIMITED BY SIZE INTO WS-LONG-MSG: STRING does not pad, so bytes past the new text keep what an
     * earlier message of the same interaction left there.
     */
    @BusinessRule("BR-COTRTLIC-036")
    public Db2ErrorMessage stringInto(String action, int sqlcode, FormattedSqlText formatted) {
        String composed = compose(action, sqlcode, formatted).longText();
        int used = Math.min(LENGTH, Alphanumeric.trim(Alphanumeric.move(action, ACTION_LENGTH)).length()
                + " SQLCODE:".length() + SQLCODE.length() + 1 + FORMATTED_LENGTH);
        return new Db2ErrorMessage(composed.substring(0, used) + longText.substring(used));
    }

    @BusinessRule("BR-COTRTLIC-036")
    public static Db2ErrorMessage compose(String action, int sqlcode, FormattedSqlText formatted) {
        String text;
        if (formatted.returnCode() == 0) {
            text = Alphanumeric.move(formatted.text(), FORMATTED_LENGTH);
        } else {
            BigDecimal code = RETURN_CODE.store(BigDecimal.valueOf(formatted.returnCode()), CobolRounding.TRUNCATION).amount();
            text = Alphanumeric.move(Alphanumeric.move("DSNTIAC CD: ", ERR_MSG_LENGTH) + RETURN_CODE_DISPLAY.format(code), FORMATTED_LENGTH);
        }
        String composed = Alphanumeric.trim(Alphanumeric.move(action, ACTION_LENGTH)) + " SQLCODE:"
                + SQLCODE.format(BigDecimal.valueOf(sqlcode)) + " " + text;
        return new Db2ErrorMessage(Alphanumeric.move(composed, LENGTH));
    }

    /** MOVE WS-LONG-MSG TO WS-RETURN-MSG: the screen keeps the first 75 characters. */
    @BusinessRule("BR-COTRTLIC-036")
    public ReturnMessage toReturnMessage() {
        return ReturnMessage.off().overwrite(longText);
    }
}
