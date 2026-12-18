package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.Optional;

/**
 * The 88-levels of TTUP-CHANGE-ACTION PIC X(1) (COTRTUPC.cbl:296-327): the screen state kept in the COMMAREA
 * between key presses. {@link #code()} is the value SET ... TO TRUE stores (the first value of the 88).
 */
@BusinessRule("BR-COTRTUPC-001")
public enum TypeUpdateState {
    /** TTUP-DETAILS-NOT-FETCHED VALUES LOW-VALUES, SPACES: the blank search screen. */
    NOT_FETCHED(TypeUpdateText.LOW_VALUE),
    /** TTUP-INVALID-SEARCH-KEYS 'K': set and overwritten in the same paragraph (BR-COTRTUPC-039). */
    INVALID_SEARCH_KEYS('K'),
    /** TTUP-DETAILS-NOT-FOUND 'X'. */
    DETAILS_NOT_FOUND('X'),
    /** TTUP-SHOW-DETAILS 'S'. */
    SHOW_DETAILS('S'),
    /** TTUP-CREATE-NEW-RECORD 'R'. */
    CREATE_NEW_RECORD('R'),
    /** TTUP-REVIEW-NEW-RECORD 'V': declared, never set. */
    REVIEW_NEW_RECORD('V'),
    /** TTUP-CONFIRM-DELETE '9'. */
    CONFIRM_DELETE('9'),
    /** TTUP-START-DELETE '8'. */
    START_DELETE('8'),
    /** TTUP-DELETE-DONE '7'. */
    DELETE_DONE('7'),
    /** TTUP-DELETE-FAILED '6'. */
    DELETE_FAILED('6'),
    /** TTUP-CHANGES-NOT-OK 'E'. */
    CHANGES_NOT_OK('E'),
    /** TTUP-CHANGES-OK-NOT-CONFIRMED 'N'. */
    CHANGES_OK_NOT_CONFIRMED('N'),
    /** TTUP-CHANGES-OKAYED-LOCK-ERROR 'L'. */
    CHANGES_OKAYED_LOCK_ERROR('L'),
    /** TTUP-CHANGES-OKAYED-BUT-FAILED 'F': never reached (BR-COTRTUPC-026). */
    CHANGES_OKAYED_BUT_FAILED('F'),
    /** TTUP-CHANGES-OKAYED-AND-DONE 'C'. */
    CHANGES_OKAYED_AND_DONE('C'),
    /** TTUP-CHANGES-BACKED-OUT 'B'. */
    CHANGES_BACKED_OUT('B');

    private final char code;

    TypeUpdateState(char code) {
        this.code = code;
    }

    public char code() {
        return code;
    }

    /** The 88 that is true for a stored byte; a byte outside every 88 gives empty. */
    public static Optional<TypeUpdateState> of(char stored) {
        if (stored == ' ') {
            return Optional.of(NOT_FETCHED);
        }
        for (TypeUpdateState s : values()) {
            if (s.code == stored) {
                return Optional.of(s);
            }
        }
        return Optional.empty();
    }

    /** TTUP-DELETE-IN-PROGRESS VALUES '9', '8', '7', '6'. */
    public boolean isDeleteInProgress() {
        return this == CONFIRM_DELETE || this == START_DELETE || this == DELETE_DONE || this == DELETE_FAILED;
    }

    /** TTUP-CHANGES-MADE VALUES 'E', 'N', 'L', 'F'. */
    public boolean isChangesMade() {
        return this == CHANGES_NOT_OK || this == CHANGES_OK_NOT_CONFIRMED || isChangesFailed();
    }

    /** TTUP-CHANGES-FAILED VALUES 'L', 'F'. */
    public boolean isChangesFailed() {
        return this == CHANGES_OKAYED_LOCK_ERROR || this == CHANGES_OKAYED_BUT_FAILED;
    }
}
