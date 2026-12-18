package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;

/** WS-CA-EACH-ROW-OUT: WS-CA-ROW-TR-CODE-OUT X(02) and WS-CA-ROW-TR-DESC-OUT X(50) (COTRTLIC.cbl:390-392). */
public record ListRow(String code, String description) {

    public static final int CODE_LENGTH = 2;
    public static final int DESCRIPTION_LENGTH = 50;

    public ListRow {
        if (code.length() != CODE_LENGTH || description.length() != DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("a list row is X(2) X(50)");
        }
    }

    public static ListRow lowValues() {
        return new ListRow(Alphanumeric.lowValues(CODE_LENGTH), Alphanumeric.lowValues(DESCRIPTION_LENGTH));
    }

    public static ListRow spaces() {
        return new ListRow(Alphanumeric.spaces(CODE_LENGTH), Alphanumeric.spaces(DESCRIPTION_LENGTH));
    }

    /** {@code WS-CA-EACH-ROW-OUT(I) EQUAL LOW-VALUES}: the row was not filled by the last read. */
    public boolean isEmpty() {
        return Alphanumeric.isLowValues(code) && Alphanumeric.isLowValues(description);
    }
}
