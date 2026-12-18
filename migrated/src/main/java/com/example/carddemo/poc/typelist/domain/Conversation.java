package com.example.carddemo.poc.typelist.domain;

/**
 * One interaction's values that cross paragraphs: EIBCALEN, the two COMMAREA parts, the mapped key, the edit
 * results, the error line, WS-LONG-MSG, WS-DB2-ERROR, and the FLG-DELETED / FLG-UPDATE-COMPLETED switches. Each
 * step returns a new value; nothing is kept between interactions except what the COMMAREA carries.
 */
public record Conversation(int commareaLength, SessionArea session, ListState state, Aid aid, EditResult edits,
                           ReturnMessage message, Db2ErrorMessage longMessage, boolean db2Error, Indicator deleted,
                           boolean updateCompleted) {

    public static Conversation start(int commareaLength, SessionArea session, ListState state) {
        return new Conversation(commareaLength, session, state, Aid.NONE, EditResult.initial(), ReturnMessage.off(),
                Db2ErrorMessage.initial(), false, Indicator.UNSET, false);
    }

    /** INITIALIZE WS-MISC-STORAGE: edits, error line, long message, Db2 switch and outcome switches. */
    public Conversation withMiscStorageInitialized() {
        return new Conversation(commareaLength, session, state, aid, EditResult.initial(), ReturnMessage.off(),
                Db2ErrorMessage.initial(), false, Indicator.UNSET, false);
    }

    public Conversation with(SessionArea s) {
        return new Conversation(commareaLength, s, state, aid, edits, message, longMessage, db2Error, deleted, updateCompleted);
    }

    public Conversation with(ListState s) {
        return new Conversation(commareaLength, session, s, aid, edits, message, longMessage, db2Error, deleted, updateCompleted);
    }

    public Conversation with(Aid a) {
        return new Conversation(commareaLength, session, state, a, edits, message, longMessage, db2Error, deleted, updateCompleted);
    }

    public Conversation with(EditResult e) {
        return new Conversation(commareaLength, session, state, aid, e, message, longMessage, db2Error, deleted, updateCompleted);
    }

    public Conversation with(ReturnMessage m) {
        return new Conversation(commareaLength, session, state, aid, edits, m, longMessage, db2Error, deleted, updateCompleted);
    }

    public Conversation with(EditStep step) {
        return new Conversation(commareaLength, session, step.state(), aid, step.edits(), step.message(), longMessage, db2Error,
                deleted, updateCompleted);
    }

    /** PERFORM 9999-FORMAT-DB2-MESSAGE: WS-LONG-MSG is rebuilt and then moved whole into the 75-byte error line. */
    public Conversation withDb2Message(Db2ErrorMessage composed) {
        return new Conversation(commareaLength, session, state, aid, edits, composed.toReturnMessage(), composed, db2Error,
                deleted, updateCompleted);
    }

    public Conversation withDb2Error() {
        return new Conversation(commareaLength, session, state, aid, edits, message, longMessage, true, deleted, updateCompleted);
    }

    public Conversation withDeleted(Indicator value) {
        return new Conversation(commareaLength, session, state, aid, edits, message, longMessage, db2Error, value, updateCompleted);
    }

    public Conversation withUpdateCompleted() {
        return new Conversation(commareaLength, session, state, aid, edits, message, longMessage, db2Error, deleted, true);
    }

    public EditStep editStep() {
        return new EditStep(edits, state, message);
    }
}
