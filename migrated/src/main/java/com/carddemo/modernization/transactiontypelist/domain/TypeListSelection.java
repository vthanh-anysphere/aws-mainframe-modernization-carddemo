package com.carddemo.modernization.transactiontypelist.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The row half of the screen edits (1100-RECEIVE-SCREEN rows, 1210-EDIT-ARRAY, 1211-EDIT-ARRAY-DESC;
 * COTRTLIC.cbl:940-953, 982-1094).
 *
 * @param selectFlags WS-EDIT-SELECT-FLAGS PIC X(7), one action code per row
 * @param selectErrors WS-EDIT-SELECT-ERROR-FLAGS PIC X(7), '1' marks a row in error
 * @param rowsIn WS-SCREEN-ROWS-IN: type code as received and the description as edited at line 944-950
 * @param actionsRequested WS-ACTIONS-REQUESTED
 * @param deletesRequested WS-DELETES-REQUESTED
 * @param updatesRequested WS-UPDATES-REQUESTED
 * @param validActions WS-VALID-ACTIONS-SELECTED
 * @param selectedRow I-SELECTED
 * @param badActions WS-BAD-SELECTION-ACTION: LOW-VALUES no, 'Y' yes
 * @param rowSelectionChanged WS-ROW-SELECTION-CHANGED: LOW-VALUES no, 'Y' yes
 * @param dataChanged WS-DATACHANGED-FLAG
 * @param rowDescription WS-ARRAY-DESCRIPTION-FLGS
 */
public record TypeListSelection(
        String selectFlags,
        String selectErrors,
        List<TypeListRow> rowsIn,
        int actionsRequested,
        int deletesRequested,
        int updatesRequested,
        int validActions,
        int selectedRow,
        TypeListFlag badActions,
        TypeListFlag rowSelectionChanged,
        TypeListDataChange dataChanged,
        TypeListDescriptionCheck rowDescription) {

    public TypeListSelection {
        if (selectFlags == null || selectFlags.length() != TypeListCommarea.PAGE_SIZE || selectErrors == null
                || selectErrors.length() != TypeListCommarea.PAGE_SIZE) {
            throw new IllegalArgumentException("selection flags are 7 characters");
        }
        rowsIn = Collections.unmodifiableList(new ArrayList<>(rowsIn));
    }

    /** After INITIALIZE WS-MISC-STORAGE. */
    public static TypeListSelection initial() {
        return new TypeListSelection(" ".repeat(TypeListCommarea.PAGE_SIZE), " ".repeat(TypeListCommarea.PAGE_SIZE),
                Collections.nCopies(TypeListCommarea.PAGE_SIZE, TypeListRow.SPACES), 0, 0, 0, 0, 0, TypeListFlag.SPACES,
                TypeListFlag.SPACES, TypeListDataChange.UNSET, TypeListDescriptionCheck.VALID);
    }

    public char select(int index1) {
        return selectFlags.charAt(index1 - 1);
    }

    public boolean rowInError(int index1) {
        return selectErrors.charAt(index1 - 1) == '1';
    }

    public TypeListRow rowIn(int index1) {
        return rowsIn.get(index1 - 1);
    }

    /** 88 WS-ONLY-1-VALID-ACTION. */
    public boolean onlyOneValidAction() {
        return validActions == 1;
    }

    /** 88 WS-ONLY-1-ACTION. */
    public boolean onlyOneAction() {
        return actionsRequested == 1;
    }

    /** The row's code is the single valid action of the screen: DELETE-REQUESTED-ON / UPDATE-REQUESTED-ON (I) AND
     * WS-ONLY-1-VALID-ACTION AND FLG-BAD-ACTIONS-SELECTED-NO (lines 1348-1358, 1391-1406). */
    public boolean soleAction(int index1, char code) {
        return select(index1) == code && onlyOneValidAction() && badActions == TypeListFlag.LOW_VALUES;
    }

    /** INITIALIZE WS-EDIT-SELECT-FLAGS (lines 773, 787). */
    public TypeListSelection withFlagsCleared() {
        return withSelectFlags(" ".repeat(TypeListCommarea.PAGE_SIZE));
    }

    /** SET SELECT-BLANK(I) TO TRUE: the first VALUE of the 88-level, a space (lines 1395, 1408). */
    public TypeListSelection withBlankSelect(int index1) {
        StringBuilder b = new StringBuilder(selectFlags);
        b.setCharAt(index1 - 1, ' ');
        return withSelectFlags(b.toString());
    }

    private TypeListSelection withSelectFlags(String flags) {
        return new TypeListSelection(flags, selectErrors, rowsIn, actionsRequested, deletesRequested, updatesRequested, validActions,
                selectedRow, badActions, rowSelectionChanged, dataChanged, rowDescription);
    }
}
