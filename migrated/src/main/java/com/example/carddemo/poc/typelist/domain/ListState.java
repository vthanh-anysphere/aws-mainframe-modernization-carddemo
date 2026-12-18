package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.PicNumber;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * WS-THIS-PROGCOMMAREA (COTRTLIC.cbl:377-418), the 427 bytes of list state that travel after the 160-byte
 * CARDDEMO-COMMAREA between interactions: the filters of the last display, the seven displayed rows, the selected
 * row, the paging keys and switches, and the pending delete and update flags. Values are kept as the legacy
 * program stores them (LOW-VALUES, spaces, single digits); the 88-level conditions are methods.
 */
@BusinessRule({"BR-COTRTLIC-008", "BR-COTRTLIC-043"})
public record ListState(String typeFilter, String descFilter, List<ListRow> rows, int rowSelected,
                        String lastTrCode, String firstTrCode, int screenNum, int lastPageDisplayed,
                        Indicator nextPage, Indicator deleteFlag, Indicator updateFlag) {

    /** WS-MAX-SCREEN-LINES PIC S9(4) COMP VALUE 7 (COTRTLIC.cbl:60). */
    public static final int MAX_SCREEN_LINES = 7;
    /** WS-CA-SCREEN-NUM and WS-CA-LAST-PAGE-DISPLAYED PIC 9(1) (COTRTLIC.cbl:403,405). */
    public static final PicNumber PAGE_DIGIT = PicNumber.of("9(1)");
    /** CA-LAST-PAGE-SHOWN VALUE 0 (COTRTLIC.cbl:406). */
    public static final int LAST_PAGE_SHOWN = 0;
    /** CA-LAST-PAGE-NOT-SHOWN VALUE 9 (COTRTLIC.cbl:407). */
    public static final int LAST_PAGE_NOT_SHOWN = 9;

    public ListState {
        rows = List.copyOf(rows);
        if (typeFilter.length() != ListRow.CODE_LENGTH || descFilter.length() != ListRow.DESCRIPTION_LENGTH
                || rows.size() != MAX_SCREEN_LINES || lastTrCode.length() != ListRow.CODE_LENGTH
                || firstTrCode.length() != ListRow.CODE_LENGTH) {
            throw new IllegalArgumentException("WS-THIS-PROGCOMMAREA field widths");
        }
        if (!PAGE_DIGIT.fits(BigDecimal.valueOf(screenNum)) || !PAGE_DIGIT.fits(BigDecimal.valueOf(lastPageDisplayed))) {
            throw new IllegalArgumentException("page fields are PIC 9(1)");
        }
    }

    /**
     * INITIALIZE WS-THIS-PROGCOMMAREA: alphanumerics to spaces (the rows included, see MIGRATION_NOTES.md),
     * numerics to zero, so every Y/LOW-VALUES switch holds a space.
     */
    public static ListState initialized() {
        return new ListState(Alphanumeric.spaces(2), Alphanumeric.spaces(50), Collections.nCopies(MAX_SCREEN_LINES, ListRow.spaces()), 0,
                Alphanumeric.spaces(2), Alphanumeric.spaces(2), 0, 0, Indicator.UNSET, Indicator.UNSET, Indicator.UNSET);
    }

    /** INITIALIZE WS-CA-PAGING-VARIABLES (COTRTLIC.cbl:1134, 1172). */
    @BusinessRule("BR-COTRTLIC-012")
    public ListState withPagingInitialized() {
        return new ListState(typeFilter, descFilter, rows, rowSelected, Alphanumeric.spaces(2), Alphanumeric.spaces(2), 0, 0,
                Indicator.UNSET, deleteFlag, updateFlag);
    }

    /** SET CA-FIRST-PAGE and CA-LAST-PAGE-NOT-SHOWN TO TRUE, as every fresh start does. */
    public ListState atFirstPage() {
        return withScreenNum(1).withLastPageDisplayed(LAST_PAGE_NOT_SHOWN);
    }

    /** ADD +1 TO WS-CA-SCREEN-NUM: no SIZE ERROR phrase, so page 9 + 1 is stored as 0 (COTRTLIC.cbl:770). */
    @BusinessRule("BR-COTRTLIC-016")
    public ListState pageDown() {
        return withScreenNum(PAGE_DIGIT.store(BigDecimal.valueOf(screenNum + 1L), CobolRounding.TRUNCATION).amount().intValueExact());
    }

    /** SUBTRACT 1 FROM WS-CA-SCREEN-NUM: the unsigned field keeps the magnitude, so 0 - 1 is stored as 1 (COTRTLIC.cbl:784). */
    @BusinessRule("BR-COTRTLIC-017")
    public ListState pageUp() {
        return withScreenNum(PAGE_DIGIT.store(BigDecimal.valueOf(screenNum - 1L), CobolRounding.TRUNCATION).amount().intValueExact());
    }

    public boolean isFirstPage() {
        return screenNum == 1;
    }

    public boolean lastPageShown() {
        return lastPageDisplayed == LAST_PAGE_SHOWN;
    }

    public boolean lastPageNotShown() {
        return lastPageDisplayed == LAST_PAGE_NOT_SHOWN;
    }

    public boolean nextPageExists() {
        return nextPage == Indicator.YES;
    }

    public boolean nextPageNotExists() {
        return nextPage == Indicator.NO;
    }

    public boolean deleteRequested() {
        return deleteFlag == Indicator.YES;
    }

    /** CA-DELETE-SUCCEEDED is LOW-VALUES, the same value as CA-DELETE-NOT-REQUESTED (COTRTLIC.cbl:411-418). */
    public boolean deleteSucceeded() {
        return deleteFlag == Indicator.NO;
    }

    public boolean updateRequested() {
        return updateFlag == Indicator.YES;
    }

    public boolean updateSucceeded() {
        return updateFlag == Indicator.NO;
    }

    public ListRow row(int index) {
        return rows.get(index - 1);
    }

    public ListState withRow(int index, ListRow row) {
        List<ListRow> copy = new ArrayList<>(rows);
        copy.set(index - 1, row);
        return withRows(copy);
    }

    /** MOVE LOW-VALUES TO WS-CA-ALL-ROWS-OUT. */
    public ListState withRowsCleared() {
        return withRows(Collections.nCopies(MAX_SCREEN_LINES, ListRow.lowValues()));
    }

    public ListState withTypeFilter(String value) {
        return new ListState(value, descFilter, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withDescFilter(String value) {
        return new ListState(typeFilter, value, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withRows(List<ListRow> value) {
        return new ListState(typeFilter, descFilter, value, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withRowSelected(int value) {
        return new ListState(typeFilter, descFilter, rows, value, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withLastTrCode(String value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, value, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withFirstTrCode(String value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, value, screenNum, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withScreenNum(int value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, firstTrCode, value, lastPageDisplayed, nextPage, deleteFlag, updateFlag);
    }

    public ListState withLastPageDisplayed(int value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, firstTrCode, screenNum, value, nextPage, deleteFlag, updateFlag);
    }

    public ListState withNextPage(Indicator value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, value, deleteFlag, updateFlag);
    }

    public ListState withDeleteFlag(Indicator value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, value, updateFlag);
    }

    public ListState withUpdateFlag(Indicator value) {
        return new ListState(typeFilter, descFilter, rows, rowSelected, lastTrCode, firstTrCode, screenNum, lastPageDisplayed, nextPage, deleteFlag, value);
    }
}
