package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.PicNumber;
import java.math.BigDecimal;

/** WS-INFO-MSG PIC X(45) and its 88-level texts (COTRTLIC.cbl:236-248). */
public record InfoMessage(String text) {

    public static final int LENGTH = 45;

    public static final InfoMessage NONE = new InfoMessage(Alphanumeric.spaces(LENGTH));
    public static final InfoMessage REC_ACTIONS = of("Type U to update, D to delete any record");
    public static final InfoMessage DELETE = of("Delete HIGHLIGHTED row ? Press F10 to confirm");
    public static final InfoMessage UPDATE = of("Update HIGHLIGHTED row. Press F10 to save");
    public static final InfoMessage DELETE_SUCCESS = of("HIGHLIGHTED row deleted.Hit Enter to continue");
    public static final InfoMessage UPDATE_SUCCESS = of("HIGHLIGHTED row was updated");

    /** WS-STRING-MID and WS-STRING-LEN PIC 9(3) (COTRTLIC.cbl:267-268). */
    private static final PicNumber POSITION = PicNumber.of("9(3)");
    /** Exact intermediate of (45 - length) / 2: one decimal is enough for a division by 2. */
    private static final PicNumber HALF = PicNumber.of("9(3)V9");

    public InfoMessage {
        if (text.length() != LENGTH) {
            throw new IllegalArgumentException("WS-INFO-MSG is X(45)");
        }
    }

    private static InfoMessage of(String literal) {
        return new InfoMessage(Alphanumeric.move(literal, LENGTH));
    }

    /** WS-NO-INFO-MESSAGE VALUES SPACES LOW-VALUES. */
    public boolean isNone() {
        return Alphanumeric.isSpaces(text) || Alphanumeric.isLowValues(text);
    }

    /**
     * Lines 1562-1571: WS-STRING-MID = (45 - LENGTH(TRIM(msg))) / 2 + 1, truncated into PIC 9(3), and the first
     * LENGTH characters of the message are moved to that position of a 45-space field.
     */
    @BusinessRule("BR-COTRTLIC-039")
    public String centred() {
        int length = Alphanumeric.trim(text).length();
        BigDecimal half = HALF.quotient(BigDecimal.valueOf(LENGTH - (long) length), BigDecimal.valueOf(2), CobolRounding.TRUNCATION).amount();
        int mid = POSITION.store(half.add(BigDecimal.ONE), CobolRounding.TRUNCATION).amount().intValueExact();
        String out = Alphanumeric.spaces(LENGTH);
        return out.substring(0, mid - 1) + text.substring(0, length) + out.substring(mid - 1 + length);
    }
}
