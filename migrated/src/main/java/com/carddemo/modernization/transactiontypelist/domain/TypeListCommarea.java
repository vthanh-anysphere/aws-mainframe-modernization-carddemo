package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * WS-THIS-PROGCOMMAREA (COTRTLIC.cbl:377-418), the program's part of the 2000-byte COMMAREA after the 160-byte
 * CARDDEMO-COMMAREA: last filters, the 7 rows shown, the selected row, the paging keys and indicators, and the
 * pending delete/update flags. Immutable; every change returns a new value.
 *
 * @param typeCd WS-CA-TYPE-CD PIC X(2)
 * @param typeDesc WS-CA-TYPE-DESC PIC X(50)
 * @param rows WS-CA-SCREEN-ROWS-OUT OCCURS 7
 * @param rowSelected WS-CA-ROW-SELECTED PIC S9(4) COMP
 * @param lastTrCode WS-CA-LAST-TR-CODE PIC X(2), start key of the next page
 * @param firstTrCode WS-CA-FIRST-TR-CODE PIC X(2), first key of the page shown
 * @param screenNum WS-CA-SCREEN-NUM PIC 9(1)
 * @param lastPageDisplayed WS-CA-LAST-PAGE-DISPLAYED PIC 9(1): 0 shown, 9 not shown
 * @param nextPageInd WS-CA-NEXT-PAGE-IND: LOW-VALUES none, 'Y' exists
 * @param deleteFlag WS-CA-DELETE-FLAG: 'Y' requested, LOW-VALUES not requested / succeeded
 * @param updateFlag WS-CA-UPDATE-FLAG: 'Y' requested, LOW-VALUES not requested / succeeded
 */
@BusinessRule({"BR-COTRTLIC-027", "BR-COTRTLIC-029"})
public record TypeListCommarea(
        String typeCd,
        String typeDesc,
        List<TypeListRow> rows,
        int rowSelected,
        String lastTrCode,
        String firstTrCode,
        int screenNum,
        int lastPageDisplayed,
        TypeListFlag nextPageInd,
        TypeListFlag deleteFlag,
        TypeListFlag updateFlag) {

    /** WS-MAX-SCREEN-LINES PIC S9(4) COMP VALUE 7 (line 60). */
    public static final int PAGE_SIZE = 7;
    /** 88 CA-LAST-PAGE-SHOWN VALUE 0. */
    public static final int LAST_PAGE_SHOWN = 0;
    /** 88 CA-LAST-PAGE-NOT-SHOWN VALUE 9. */
    public static final int LAST_PAGE_NOT_SHOWN = 9;

    public TypeListCommarea {
        if (rows == null || rows.size() != PAGE_SIZE) {
            throw new IllegalArgumentException("the program area holds exactly " + PAGE_SIZE + " rows");
        }
        rows = Collections.unmodifiableList(new ArrayList<>(rows));
    }

    /** INITIALIZE WS-THIS-PROGCOMMAREA: alphanumerics to spaces, numerics to zero, flags to a space. */
    public static TypeListCommarea initialized() {
        return new TypeListCommarea("  ", " ".repeat(TypeListRow.DESCRIPTION_LENGTH), Collections.nCopies(PAGE_SIZE, TypeListRow.SPACES),
                0, "  ", "  ", 0, 0, TypeListFlag.SPACES, TypeListFlag.SPACES, TypeListFlag.SPACES);
    }

    /** The fresh-start state: initialised, SET CA-FIRST-PAGE and SET CA-LAST-PAGE-NOT-SHOWN (lines 524-525, 552-553). */
    public static TypeListCommarea firstPage() {
        return initialized().withScreenNum(1).withLastPageDisplayed(LAST_PAGE_NOT_SHOWN);
    }

    public TypeListRow row(int index1) {
        return rows.get(index1 - 1);
    }

    /** INITIALIZE WS-CA-PAGING-VARIABLES (lines 1134, 1172): keys to spaces, counters to zero, indicator to a space. */
    public TypeListCommarea withPagingReset() {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, "  ", "  ", 0, 0, TypeListFlag.SPACES, deleteFlag, updateFlag);
    }

    public TypeListCommarea withTypeCd(String value) {
        return new TypeListCommarea(value, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withTypeDesc(String value) {
        return new TypeListCommarea(typeCd, value, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withRows(List<TypeListRow> value) {
        return new TypeListCommarea(typeCd, typeDesc, value, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withRow(int index1, TypeListRow row) {
        List<TypeListRow> copy = new ArrayList<>(rows);
        copy.set(index1 - 1, row);
        return withRows(copy);
    }

    public TypeListCommarea withRowSelected(int value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, value, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withLastTrCode(String value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, value, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withFirstTrCode(String value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, value, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withScreenNum(int value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, value, lastPageDisplayed,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withLastPageDisplayed(int value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, screenNum, value,
                nextPageInd, deleteFlag, updateFlag);
    }

    public TypeListCommarea withNextPageInd(TypeListFlag value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                value, deleteFlag, updateFlag);
    }

    public TypeListCommarea withDeleteFlag(TypeListFlag value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, value, updateFlag);
    }

    public TypeListCommarea withUpdateFlag(TypeListFlag value) {
        return new TypeListCommarea(typeCd, typeDesc, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed,
                nextPageInd, deleteFlag, value);
    }

    public boolean isFirstPage() {
        return screenNum == 1;
    }

    public boolean deleteRequested() {
        return deleteFlag == TypeListFlag.YES;
    }

    public boolean updateRequested() {
        return updateFlag == TypeListFlag.YES;
    }
}
