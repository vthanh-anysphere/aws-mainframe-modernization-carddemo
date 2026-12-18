package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;

/**
 * What one key press of COTRTUPC works on, passed from step to step as a value: the two COMMAREA parts, the stored
 * key (CCARD-AID) and the WS-MISC-STORAGE items later paragraphs test: WS-RETURN-MSG X(75), WS-INPUT-FLAG (error
 * or not), the edit flags, WS-DATACHANGED-FLAG, WS-TRANTYPE-MASTER-READ-FLAG and WS-DISP-SQLCODE PIC ----9.
 */
public record TypeUpdateWork(
        CardDemoCommarea common,
        TypeUpdateCommarea program,
        TypeUpdateKey aid,
        String returnMessage,
        boolean inputError,
        TypeUpdateFlag typeFlag,
        TypeUpdateFlag descriptionFlag,
        TypeUpdateChange changed,
        boolean found,
        String displaySqlcode) {

    /** INITIALIZE WS-MISC-STORAGE (COTRTUPC.cbl:352-354) and SET WS-RETURN-MSG-OFF (COTRTUPC.cbl:362). */
    public static TypeUpdateWork start(CardDemoCommarea common, TypeUpdateCommarea program, TypeUpdateKey aid) {
        return new TypeUpdateWork(common, program, aid, TypeUpdateMessages.RETURN_MSG_OFF, false, TypeUpdateFlag.UNSET,
                TypeUpdateFlag.UNSET, TypeUpdateChange.UNSET, false, TypeUpdateSqlResult.display(0));
    }

    /** INITIALIZE WS-MISC-STORAGE again: messages and flags cleared, the COMMAREA parts and the key kept. */
    public TypeUpdateWork clearedStorage() {
        return start(common, program, aid);
    }

    public boolean isState(TypeUpdateState s) {
        return program.is(s);
    }

    /** WS-RETURN-MSG-OFF: the error line is still spaces. */
    public boolean messageOff() {
        return returnMessage.equals(TypeUpdateMessages.RETURN_MSG_OFF);
    }

    public boolean messageIs(String padded) {
        return returnMessage.equals(padded);
    }

    /** SET an 88 of WS-RETURN-MSG only while no message is set: the first message of a key press wins. */
    public TypeUpdateWork withFirstMessage(String padded) {
        return messageOff() ? withMessage(padded) : this;
    }

    public TypeUpdateWork withMessage(String padded) {
        return new TypeUpdateWork(common, program, aid, TypeUpdateText.fit(padded, TypeUpdateMessages.RETURN_WIDTH), inputError,
                typeFlag, descriptionFlag, changed, found, displaySqlcode);
    }

    /** STRING ... DELIMITED BY SIZE INTO WS-RETURN-MSG. */
    public TypeUpdateWork withStringIntoMessage(String... parts) {
        return withMessage(TypeUpdateText.stringInto(returnMessage, parts));
    }

    public TypeUpdateWork withState(TypeUpdateState s) {
        return withProgram(program.withState(s));
    }

    public TypeUpdateWork withProgram(TypeUpdateCommarea p) {
        return new TypeUpdateWork(common, p, aid, returnMessage, inputError, typeFlag, descriptionFlag, changed, found, displaySqlcode);
    }

    public TypeUpdateWork withCommon(CardDemoCommarea c) {
        return new TypeUpdateWork(c, program, aid, returnMessage, inputError, typeFlag, descriptionFlag, changed, found, displaySqlcode);
    }

    public TypeUpdateWork withInputError(boolean error) {
        return new TypeUpdateWork(common, program, aid, returnMessage, error, typeFlag, descriptionFlag, changed, found, displaySqlcode);
    }

    public TypeUpdateWork withTypeFlag(TypeUpdateFlag f) {
        return new TypeUpdateWork(common, program, aid, returnMessage, inputError, f, descriptionFlag, changed, found, displaySqlcode);
    }

    public TypeUpdateWork withDescriptionFlag(TypeUpdateFlag f) {
        return new TypeUpdateWork(common, program, aid, returnMessage, inputError, typeFlag, f, changed, found, displaySqlcode);
    }

    public TypeUpdateWork withChanged(TypeUpdateChange c) {
        return new TypeUpdateWork(common, program, aid, returnMessage, inputError, typeFlag, descriptionFlag, c, found, displaySqlcode);
    }

    public TypeUpdateWork withFound(boolean f) {
        return new TypeUpdateWork(common, program, aid, returnMessage, inputError, typeFlag, descriptionFlag, changed, f, displaySqlcode);
    }

    public TypeUpdateWork withDisplaySqlcode(String d) {
        return new TypeUpdateWork(common, program, aid, returnMessage, inputError, typeFlag, descriptionFlag, changed, found, d);
    }

    public boolean noChangesFound() {
        return changed == TypeUpdateChange.NO_CHANGES_FOUND;
    }
}
