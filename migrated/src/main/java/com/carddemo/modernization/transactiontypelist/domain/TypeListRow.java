package com.carddemo.modernization.transactiontypelist.domain;

/**
 * One list row, WS-CA-EACH-ROW-OUT / WS-EACH-ROW-IN (COTRTLIC.cbl:165-172, 388-392): type code PIC X(2) and
 * description PIC X(50). A row the program never filled holds LOW-VALUES ({@link #EMPTY}).
 */
public record TypeListRow(String code, String description) {

    public static final int CODE_LENGTH = 2;
    public static final int DESCRIPTION_LENGTH = 50;
    /** MOVE LOW-VALUES TO WS-CA-ALL-ROWS-OUT (lines 1604, 1729). */
    public static final TypeListRow EMPTY = new TypeListRow(TypeListText.lowValues(CODE_LENGTH), TypeListText.lowValues(DESCRIPTION_LENGTH));
    /** The row after INITIALIZE WS-THIS-PROGCOMMAREA. */
    public static final TypeListRow SPACES = new TypeListRow("  ", " ".repeat(DESCRIPTION_LENGTH));

    public TypeListRow {
        if (code == null || code.length() != CODE_LENGTH || description == null || description.length() != DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("a row is a 2-character code and a 50-character description");
        }
    }

    /** A fetched row: CHAR(2) code and VARCHAR(50) text in a space-initialised host structure (lines 1624, 1751). */
    public static TypeListRow fetched(String code, String description) {
        return new TypeListRow(TypeListText.pad(code, CODE_LENGTH), TypeListText.pad(description, DESCRIPTION_LENGTH));
    }

    public boolean isLowValues() {
        return TypeListText.isLowValues(code) && TypeListText.isLowValues(description);
    }
}
