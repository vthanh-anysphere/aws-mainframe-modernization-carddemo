package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * TTUP-CHANGE-ACTION PIC X(1), the screen state carried in the COMMAREA (COTRTUPC.cbl:296-327). Kept as the byte
 * itself, not an enum, because the program tests 88-level conditions: a byte no condition names (from a COMMAREA
 * this program did not write) must fall through every WHEN the way it does in the legacy code.
 * SET ... TO TRUE stores the first VALUE of the condition, so "no details fetched" is LOW-VALUES.
 */
@BusinessRule("BR-COTRTUPC-003")
public record ChangeAction(char code) {

    public static final char LOW_VALUE = '\u0000';

    public static final ChangeAction DETAILS_NOT_FETCHED = new ChangeAction(LOW_VALUE);
    /** INITIALIZE WS-THIS-PROGCOMMAREA stores a space, which also reads as "no details fetched". */
    public static final ChangeAction INITIALIZED = new ChangeAction(' ');
    public static final ChangeAction INVALID_SEARCH_KEYS = new ChangeAction('K');
    public static final ChangeAction DETAILS_NOT_FOUND = new ChangeAction('X');
    public static final ChangeAction SHOW_DETAILS = new ChangeAction('S');
    public static final ChangeAction CREATE_NEW_RECORD = new ChangeAction('R');
    public static final ChangeAction REVIEW_NEW_RECORD = new ChangeAction('V');
    public static final ChangeAction CONFIRM_DELETE = new ChangeAction('9');
    public static final ChangeAction START_DELETE = new ChangeAction('8');
    public static final ChangeAction DELETE_DONE = new ChangeAction('7');
    public static final ChangeAction DELETE_FAILED = new ChangeAction('6');
    public static final ChangeAction CHANGES_NOT_OK = new ChangeAction('E');
    public static final ChangeAction CHANGES_OK_NOT_CONFIRMED = new ChangeAction('N');
    public static final ChangeAction CHANGES_OKAYED_LOCK_ERROR = new ChangeAction('L');
    public static final ChangeAction CHANGES_OKAYED_BUT_FAILED = new ChangeAction('F');
    public static final ChangeAction CHANGES_OKAYED_AND_DONE = new ChangeAction('C');
    public static final ChangeAction CHANGES_BACKED_OUT = new ChangeAction('B');

    public boolean detailsNotFetched() {
        return code == LOW_VALUE || code == ' ';
    }

    public boolean invalidSearchKeys() {
        return code == 'K';
    }

    public boolean detailsNotFound() {
        return code == 'X';
    }

    public boolean showDetails() {
        return code == 'S';
    }

    public boolean createNewRecord() {
        return code == 'R';
    }

    public boolean deleteInProgress() {
        return code == '9' || code == '8' || code == '7' || code == '6';
    }

    public boolean confirmDelete() {
        return code == '9';
    }

    public boolean deleteDone() {
        return code == '7';
    }

    public boolean deleteFailed() {
        return code == '6';
    }

    public boolean changesMade() {
        return code == 'E' || code == 'N' || code == 'L' || code == 'F';
    }

    public boolean changesNotOk() {
        return code == 'E';
    }

    public boolean changesOkNotConfirmed() {
        return code == 'N';
    }

    public boolean changesFailed() {
        return code == 'L' || code == 'F';
    }

    public boolean changesOkayedLockError() {
        return code == 'L';
    }

    public boolean changesOkayedButFailed() {
        return code == 'F';
    }

    public boolean changesOkayedAndDone() {
        return code == 'C';
    }

    public boolean changesBackedOut() {
        return code == 'B';
    }
}
