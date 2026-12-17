package com.example.modernization.poc.cotrtlic;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * WS-THIS-PROGCOMMAREA (COTRTLIC.cbl:377-418): the program's own COMMAREA extension, carried in
 * {@code programState}. Alphanumeric items keep their COBOL width; LOW-VALUES are kept as
 * {@code '\u0000'} characters so the legacy 88-level tests (LOW-VALUES vs SPACES) still differ.
 */
@BusinessRule("BR-COTRTLIC-038")
final class CotrtlicState {
    static final int ROWS = 7;
    static final char LOW = '\u0000';

    /** WS-CA-TYPE-CD PIC X(02). */
    String typeCd;
    /** WS-CA-TYPE-DESC PIC X(50). */
    String typeDesc;
    /** WS-CA-ROW-TR-CODE-OUT(1..7) PIC X(02). */
    final String[] rowCode = new String[ROWS];
    /** WS-CA-ROW-TR-DESC-OUT(1..7) PIC X(50). */
    final String[] rowDesc = new String[ROWS];
    /** WS-CA-ROW-SELECTED PIC S9(4) COMP. */
    int rowSelected;
    /** WS-CA-LAST-TR-CODE PIC X(02). */
    String lastTrCode;
    /** WS-CA-FIRST-TR-CODE PIC X(02). */
    String firstTrCode;
    /** WS-CA-SCREEN-NUM PIC 9(1): 1 = CA-FIRST-PAGE. */
    int screenNum;
    /** WS-CA-LAST-PAGE-DISPLAYED PIC 9(1): 0 = shown, 9 = not shown. */
    int lastPageDisplayed;
    /** WS-CA-NEXT-PAGE-IND: 'Y' = exists, LOW-VALUES = not exists. */
    char nextPageInd;
    /** WS-CA-DELETE-FLAG: 'Y' = requested, LOW-VALUES = not requested / succeeded. */
    char deleteFlag;
    /** WS-CA-UPDATE-FLAG: 'Y' = requested, LOW-VALUES = not requested / succeeded. */
    char updateFlag;

    CotrtlicState() {
        initialize();
    }

    /** INITIALIZE WS-THIS-PROGCOMMAREA: alphanumerics to spaces, numerics to zero. */
    void initialize() {
        typeCd = "  ";
        typeDesc = " ".repeat(50);
        Arrays.fill(rowCode, "  ");
        Arrays.fill(rowDesc, " ".repeat(50));
        rowSelected = 0;
        deleteFlag = ' ';
        updateFlag = ' ';
        initializePaging();
    }

    /** INITIALIZE WS-CA-PAGING-VARIABLES. */
    void initializePaging() {
        lastTrCode = "  ";
        firstTrCode = "  ";
        screenNum = 0;
        lastPageDisplayed = 0;
        nextPageInd = ' ';
    }

    /** MOVE LOW-VALUES TO WS-CA-ALL-ROWS-OUT. */
    void rowsLowValues() {
        Arrays.fill(rowCode, String.valueOf(LOW).repeat(2));
        Arrays.fill(rowDesc, String.valueOf(LOW).repeat(50));
    }

    /** WS-CA-EACH-ROW-OUT(i) EQUAL LOW-VALUES (i is 1-based). */
    boolean rowIsLowValues(int i) {
        return CotrtlicProgram.isLow(rowCode[i - 1]) && CotrtlicProgram.isLow(rowDesc[i - 1]);
    }

    Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("typeCd", typeCd);
        m.put("typeDesc", typeDesc);
        m.put("rowCodes", new ArrayList<>(List.of(rowCode)));
        m.put("rowDescs", new ArrayList<>(List.of(rowDesc)));
        m.put("rowSelected", rowSelected);
        m.put("lastTrCode", lastTrCode);
        m.put("firstTrCode", firstTrCode);
        m.put("screenNum", screenNum);
        m.put("lastPageDisplayed", lastPageDisplayed);
        m.put("nextPageInd", String.valueOf(nextPageInd));
        m.put("deleteFlag", String.valueOf(deleteFlag));
        m.put("updateFlag", String.valueOf(updateFlag));
        return m;
    }

    /** Missing keys take their INITIALIZE value (spaces / zero). */
    static CotrtlicState fromMap(Map<String, Object> m) {
        CotrtlicState s = new CotrtlicState();
        if (m == null) {
            return s;
        }
        s.typeCd = str(m.get("typeCd"), 2);
        s.typeDesc = str(m.get("typeDesc"), 50);
        list(m.get("rowCodes"), s.rowCode, 2);
        list(m.get("rowDescs"), s.rowDesc, 50);
        s.rowSelected = num(m.get("rowSelected"));
        s.lastTrCode = str(m.get("lastTrCode"), 2);
        s.firstTrCode = str(m.get("firstTrCode"), 2);
        s.screenNum = Math.floorMod(num(m.get("screenNum")), 10);
        s.lastPageDisplayed = Math.floorMod(num(m.get("lastPageDisplayed")), 10);
        s.nextPageInd = chr(m.get("nextPageInd"));
        s.deleteFlag = chr(m.get("deleteFlag"));
        s.updateFlag = chr(m.get("updateFlag"));
        return s;
    }

    private static String str(Object o, int width) {
        return Cobol.pic(o == null ? null : o.toString(), width);
    }

    private static void list(Object o, String[] target, int width) {
        if (o instanceof List<?> l) {
            for (int i = 0; i < ROWS && i < l.size(); i++) {
                target[i] = str(l.get(i), width);
            }
        }
    }

    private static int num(Object o) {
        if (o instanceof Number n) {
            return n.intValue();
        }
        if (o == null || o.toString().isBlank()) {
            return 0;
        }
        return Integer.parseInt(o.toString().trim());
    }

    private static char chr(Object o) {
        String v = o == null ? "" : o.toString();
        return v.isEmpty() ? ' ' : v.charAt(0);
    }
}
