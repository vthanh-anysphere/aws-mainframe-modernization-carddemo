package com.example.modernization.poc.cotrtlic;

import com.example.modernization.shared.BusinessRule;

/**
 * WS-THIS-PROGCOMMAREA (COTRTLIC.cbl:377-418), the program's own 427-byte COMMAREA extension that
 * follows CARDDEMO-COMMAREA. Passed back to the caller as the opaque {@code programState}.
 * Text fields keep their PIC X widths; LOW-VALUES are {@code '\u0000'} characters.
 */
@BusinessRule("BR-COTRTLIC-040")
public class CotrtlicState {
    public static final int ROWS = 7;

    /** WS-CA-TYPE-CD X(2): type filter used for the previous screen. */
    public String typeCd;
    /** WS-CA-TYPE-DESC X(50): description filter used for the previous screen. */
    public String typeDesc;
    /** WS-CA-ROW-TR-CODE-OUT(1..7) X(2). */
    public String[] rowCode = new String[ROWS];
    /** WS-CA-ROW-TR-DESC-OUT(1..7) X(50). */
    public String[] rowDesc = new String[ROWS];
    /** WS-CA-ROW-SELECTED S9(4) COMP: topmost row with D/U on the previous screen. */
    public int rowSelected;
    /** WS-CA-LAST-TR-CODE X(2): start key of the next page. */
    public String lastTrCode;
    /** WS-CA-FIRST-TR-CODE X(2): code of row 1 of the current page. */
    public String firstTrCode;
    /** WS-CA-SCREEN-NUM 9(1); 88 CA-FIRST-PAGE = 1. */
    public int screenNum;
    /** WS-CA-LAST-PAGE-DISPLAYED 9(1); 0 = CA-LAST-PAGE-SHOWN, 9 = CA-LAST-PAGE-NOT-SHOWN. */
    public int lastPageDisplayed;
    /** WS-CA-NEXT-PAGE-IND X(1); 'Y' = exists, LOW-VALUES = not exists. */
    public String nextPageInd;
    /** WS-CA-DELETE-FLAG X(1); 'Y' = requested, LOW-VALUES = not requested / succeeded. */
    public String deleteFlag;
    /** WS-CA-UPDATE-FLAG X(1); 'Y' = requested, LOW-VALUES = not requested / succeeded. */
    public String updateFlag;

    public CotrtlicState() {}

    /** INITIALIZE WS-THIS-PROGCOMMAREA: alphanumerics to spaces, numerics to zero. */
    public static CotrtlicState initialized() {
        CotrtlicState s = new CotrtlicState();
        s.typeCd = CobolText.spaces(2);
        s.typeDesc = CobolText.spaces(50);
        for (int i = 0; i < ROWS; i++) {
            s.rowCode[i] = CobolText.spaces(2);
            s.rowDesc[i] = CobolText.spaces(50);
        }
        s.rowSelected = 0;
        s.initializePaging();
        s.deleteFlag = " ";
        s.updateFlag = " ";
        return s;
    }

    /** INITIALIZE WS-CA-PAGING-VARIABLES. */
    void initializePaging() {
        lastTrCode = CobolText.spaces(2);
        firstTrCode = CobolText.spaces(2);
        screenNum = 0;
        lastPageDisplayed = 0;
        nextPageInd = " ";
    }

    /** WS-CA-EACH-ROW-OUT(i) EQUAL LOW-VALUES (i is 1-based). */
    boolean rowIsEmpty(int i) {
        return CobolText.isAllLow(rowCode[i - 1]) && CobolText.isAllLow(rowDesc[i - 1]);
    }

    public CotrtlicState copy() {
        CotrtlicState c = new CotrtlicState();
        c.typeCd = typeCd;
        c.typeDesc = typeDesc;
        c.rowCode = rowCode.clone();
        c.rowDesc = rowDesc.clone();
        c.rowSelected = rowSelected;
        c.lastTrCode = lastTrCode;
        c.firstTrCode = firstTrCode;
        c.screenNum = screenNum;
        c.lastPageDisplayed = lastPageDisplayed;
        c.nextPageInd = nextPageInd;
        c.deleteFlag = deleteFlag;
        c.updateFlag = updateFlag;
        return c;
    }
}
