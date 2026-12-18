package com.carddemo.modernization.transactiontypelist.domain;

/**
 * Everything 1000-RECEIVE-MAP leaves behind for the rest of the task (COTRTLIC.cbl:919-1271). When the screen is
 * not received (entry from another program, direct start), the values are those of INITIALIZE WS-MISC-STORAGE.
 *
 * @param inputError WS-INPUT-FLAG: INPUT-ERROR ('1') or INPUT-OK
 * @param protectRows FLG-PROTECT-SELECT-ROWS-YES
 * @param filters the filter edits
 * @param selection the row edits
 */
public record TypeListEdits(boolean inputError, boolean protectRows, TypeListFilters filters, TypeListSelection selection) {

    public static TypeListEdits notReceived() {
        return new TypeListEdits(false, false, TypeListFilters.initial(), TypeListSelection.initial());
    }

    public TypeListEdits withInputError() {
        return new TypeListEdits(true, protectRows, filters, selection);
    }

    public TypeListEdits withSelection(TypeListSelection value) {
        return new TypeListEdits(inputError, protectRows, filters, value);
    }
}
