package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;

/**
 * The values one CTLI task carries from paragraph to paragraph. Nothing survives the task except the COMMAREA
 * returned at the end (INITIALIZE at COTRTLIC.cbl:500); every step returns a new value.
 *
 * @param commareaReceived EIBCALEN &gt; 0
 * @param commarea CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy)
 * @param programArea WS-THIS-PROGCOMMAREA
 * @param aid CCARD-AID
 * @param edits the screen edits, or their initial values when the screen was not received
 * @param messages WS-RETURN-MSG and WS-LONG-MSG
 * @param db2Error 88 WS-DB2-ERROR
 * @param deleted 88 FLG-DELETED-YES
 * @param updateCompleted 88 FLG-UPDATE-COMPLETED
 * @param startKey WS-START-KEY PIC X(2)
 */
public record TypeListTask(
        boolean commareaReceived,
        CardDemoCommarea commarea,
        TypeListCommarea programArea,
        TypeListAid aid,
        TypeListEdits edits,
        TypeListMessageArea messages,
        boolean db2Error,
        boolean deleted,
        boolean updateCompleted,
        String startKey) {

    public static TypeListTask start(boolean commareaReceived, CardDemoCommarea commarea, TypeListCommarea programArea, TypeListAid aid) {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, TypeListEdits.notReceived(), TypeListMessageArea.initial(),
                false, false, false, "  ");
    }

    public TypeListTask withCommarea(CardDemoCommarea value) {
        return new TypeListTask(commareaReceived, value, programArea, aid, edits, messages, db2Error, deleted, updateCompleted, startKey);
    }

    public TypeListTask withProgramArea(TypeListCommarea value) {
        return new TypeListTask(commareaReceived, commarea, value, aid, edits, messages, db2Error, deleted, updateCompleted, startKey);
    }

    public TypeListTask withAid(TypeListAid value) {
        return new TypeListTask(commareaReceived, commarea, programArea, value, edits, messages, db2Error, deleted, updateCompleted, startKey);
    }

    public TypeListTask withEdits(TypeListEdits value) {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, value, messages, db2Error, deleted, updateCompleted, startKey);
    }

    public TypeListTask withMessages(TypeListMessageArea value) {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, edits, value, db2Error, deleted, updateCompleted, startKey);
    }

    public TypeListTask withDb2Error() {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, edits, messages, true, deleted, updateCompleted, startKey);
    }

    public TypeListTask withDeleted(boolean value) {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, edits, messages, db2Error, value, updateCompleted, startKey);
    }

    public TypeListTask withUpdateCompleted() {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, edits, messages, db2Error, deleted, true, startKey);
    }

    public TypeListTask withStartKey(String value) {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, edits, messages, db2Error, deleted, updateCompleted, value);
    }

    /** INITIALIZE WS-MISC-STORAGE: edits, messages, Db2 flag, status flags and the start key back to their initial values. */
    public TypeListTask withMiscStorageReset() {
        return new TypeListTask(commareaReceived, commarea, programArea, aid, TypeListEdits.notReceived(), TypeListMessageArea.initial(),
                false, false, false, "  ");
    }

    public boolean fromThisProgram() {
        return TypeListLiterals.THIS_PROGRAM.equals(commarea.fromProgram());
    }
}
