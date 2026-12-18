package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.Intrinsics;
import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;
import java.math.BigDecimal;

/** WS-INFO-MSG PIC X(40) and its 88-level texts (COTRTUPC.cbl:142-165). */
public record InfoMessage(String text) {

    public static final int LENGTH = 40;

    public static final String FOUND_TRANTYPE_DATA = "Selected transaction type shown above";
    public static final String PROMPT_FOR_SEARCH_KEYS = "Enter transaction type to be maintained";
    public static final String PROMPT_CREATE_NEW_RECORD = "Press F05 to add. F12 to cancel";
    public static final String PROMPT_DELETE_CONFIRM = "Delete this record ? Press F4 to confirm";
    public static final String CONFIRM_DELETE_SUCCESS = "Delete successful.";
    public static final String PROMPT_FOR_CHANGES = "Update transaction type details shown.";
    public static final String PROMPT_FOR_NEWDATA = "Enter new transaction type details.";
    public static final String PROMPT_FOR_CONFIRMATION = "Changes validated.Press F5 to save";
    public static final String CONFIRM_UPDATE_SUCCESS = "Changes committed to database";
    public static final String INFORM_FAILURE = "Changes unsuccessful";

    /** WS-STRING-LEN and WS-STRING-MID PIC 9(3); the halving keeps one decimal so the COMPUTE truncates once. */
    private static final PicNumber STRING_POSITION = PicNumber.of("9(3)");
    private static final PicNumber HALF_WIDTH = PicNumber.of("9(3)V9");

    public InfoMessage {
        if (text.length() != LENGTH) {
            throw new IllegalArgumentException("WS-INFO-MSG is X(40)");
        }
    }

    /** INITIALIZE, and SET WS-NO-INFO-MESSAGE TO TRUE (its first VALUE is SPACES). */
    public static InfoMessage none() {
        return new InfoMessage(Alphanumeric.spaces(LENGTH));
    }

    public static InfoMessage of(String conditionValue) {
        return new InfoMessage(Alphanumeric.move(conditionValue, LENGTH));
    }

    /** 88 WS-NO-INFO-MESSAGE VALUES SPACES LOW-VALUES. */
    public boolean isNone() {
        return Alphanumeric.isSpaces(text) || Alphanumeric.isLowValues(text);
    }

    /**
     * WS-STRING-OUT (COTRTUPC.cbl:1251-1260): the text centred in 40 characters. WS-STRING-MID = (40 - length) / 2 + 1,
     * stored in PIC 9(3) without ROUNDED, so a 39-character text starts in position 1.
     */
    @BusinessRule("BR-COTRTUPC-042")
    public String centred() {
        int length = Intrinsics.trim(text).length();
        if (length == 0) {
            return Alphanumeric.spaces(LENGTH);
        }
        Money half = HALF_WIDTH.quotient(BigDecimal.valueOf((long) LENGTH - length), BigDecimal.valueOf(2), CobolRounding.TRUNCATION);
        int mid = STRING_POSITION.store(half.amount().add(BigDecimal.ONE), CobolRounding.TRUNCATION).amount().intValueExact();
        String out = Alphanumeric.spaces(mid - 1) + text.substring(0, length);
        return Alphanumeric.move(out, LENGTH);
    }
}
