package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The part of WS-MISC-STORAGE that the input edits fill and later paragraphs read: the received filters and rows,
 * the row selections and their counts, and the edit switches. {@link #initial()} is the state INITIALIZE
 * WS-MISC-STORAGE leaves (COTRTLIC.cbl:500-502), which is what the screen logic sees when no map was received.
 * Row lists are indexed 0..6 for screen rows 1..7.
 */
public record EditResult(String inTypeCd, String inTypeDesc, List<String> selections, List<String> rowCodesIn,
                         List<String> rowDescsIn, List<Boolean> selectErrors,
                         int actionsRequested, int deletesRequested, int updatesRequested, int validActions, int selected,
                         boolean inputError, FilterEdit typeFilter, FilterEdit descFilter,
                         String typeCdFilter, String typeDescFilter,
                         Indicator typeFilterChanged, Indicator descFilterChanged, Indicator rowSelectionChanged,
                         Indicator badActions, DescriptionEdit rowDescription, boolean changesOccurred,
                         boolean protectSelectRows) {

    /** WS-TYPE-DESC-FILTER PIC X(52). */
    public static final int DESC_FILTER_LENGTH = 52;

    public EditResult {
        selections = List.copyOf(selections);
        rowCodesIn = List.copyOf(rowCodesIn);
        rowDescsIn = List.copyOf(rowDescsIn);
        selectErrors = List.copyOf(selectErrors);
    }

    public static EditResult initial() {
        int n = ListState.MAX_SCREEN_LINES;
        return new EditResult(Alphanumeric.spaces(2), Alphanumeric.spaces(50), Collections.nCopies(n, " "),
                Collections.nCopies(n, Alphanumeric.spaces(2)), Collections.nCopies(n, Alphanumeric.spaces(50)),
                Collections.nCopies(n, false), 0, 0, 0, 0, 0, false, FilterEdit.BLANK, FilterEdit.BLANK,
                Alphanumeric.spaces(2), Alphanumeric.spaces(DESC_FILTER_LENGTH),
                Indicator.UNSET, Indicator.UNSET, Indicator.UNSET, Indicator.UNSET, DescriptionEdit.VALID, false, false);
    }

    /** WS-ONLY-1-ACTION. */
    public boolean onlyOneAction() {
        return actionsRequested == 1;
    }

    /** WS-MORETHAN1ACTION VALUES 2 THRU 7. */
    public boolean moreThanOneAction() {
        return actionsRequested >= 2 && actionsRequested <= ListState.MAX_SCREEN_LINES;
    }

    /** WS-ONLY-1-VALID-ACTION. */
    public boolean onlyOneValidAction() {
        return validActions == 1;
    }

    public String selection(int row) {
        return selections.get(row - 1);
    }

    /** DELETE-REQUESTED-ON(I) or UPDATE-REQUESTED-ON(I) with exactly one valid action and no bad action. */
    public boolean actionArmed(int row, String flag) {
        return selection(row).equals(flag) && onlyOneValidAction() && badActions == Indicator.NO;
    }

    /** INITIALIZE WS-EDIT-SELECT-FLAGS: the seven selections become spaces. */
    public EditResult withSelectionsCleared() {
        return withSelections(Collections.nCopies(ListState.MAX_SCREEN_LINES, " "));
    }

    public EditResult withSelection(int row, String value) {
        List<String> copy = new ArrayList<>(selections);
        copy.set(row - 1, value);
        return withSelections(copy);
    }

    public EditResult withInputError() {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, true, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withProtectSelectRows() {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, true);
    }

    public EditResult withReceived(String typeCd, String typeDesc, List<String> sel, List<String> codes, List<String> descs) {
        return new EditResult(typeCd, typeDesc, sel, codes, descs, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withSelections(List<String> value) {
        return new EditResult(inTypeCd, inTypeDesc, value, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withCounts(int actions, int deletes, int updates, int valid) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actions, deletes,
                updates, valid, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withSelectionOutcome(List<Boolean> errors, int selectedRow, Indicator bad, Indicator selectionChanged) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, errors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selectedRow, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, selectionChanged, bad, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withRowDescription(DescriptionEdit edit, boolean changed) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, edit, changed, protectSelectRows);
    }

    public EditResult withTypeFilter(FilterEdit edit, String filterValue) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, edit, descFilter, filterValue, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withDescFilter(FilterEdit edit, String filterValue) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, edit, typeCdFilter, filterValue, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withFilterEdits(FilterEdit type, FilterEdit desc) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, type, desc, typeCdFilter, typeDescFilter, typeFilterChanged,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withTypeFilterChanged(Indicator value) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, value,
                descFilterChanged, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }

    public EditResult withDescFilterChanged(Indicator value) {
        return new EditResult(inTypeCd, inTypeDesc, selections, rowCodesIn, rowDescsIn, selectErrors, actionsRequested, deletesRequested,
                updatesRequested, validActions, selected, inputError, typeFilter, descFilter, typeCdFilter, typeDescFilter, typeFilterChanged,
                value, rowSelectionChanged, badActions, rowDescription, changesOccurred, protectSelectRows);
    }
}
