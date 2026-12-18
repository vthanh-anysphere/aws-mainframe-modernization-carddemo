package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;

/** The key checks COTRTUPC makes before acting on a key press. */
public final class TypeUpdateKeys {

    private TypeUpdateKeys() {
    }

    /** 0001-CHECK-PFKEYS (COTRTUPC.cbl:577-608): whether the stored key is accepted in the stored state. */
    @BusinessRule("BR-COTRTUPC-005")
    public static boolean accepted(TypeUpdateKey aid, TypeUpdateCommarea p) {
        return aid == TypeUpdateKey.PF3
                || (aid == TypeUpdateKey.ENTER && !p.is(TypeUpdateState.CONFIRM_DELETE))
                || (aid == TypeUpdateKey.PF4 && (p.is(TypeUpdateState.SHOW_DETAILS) || p.is(TypeUpdateState.CONFIRM_DELETE)))
                || (aid == TypeUpdateKey.PF5 && (p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)
                        || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || isDeleteInProgress(p)))
                || (aid == TypeUpdateKey.PF12 && (p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED) || p.is(TypeUpdateState.SHOW_DETAILS)
                        || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || p.is(TypeUpdateState.CONFIRM_DELETE)
                        || p.is(TypeUpdateState.CREATE_NEW_RECORD)));
    }

    /** 0001-CHECK-PFKEYS: a rejected key sets 'Invalid key pressed' unless a message is already set. */
    @BusinessRule("BR-COTRTUPC-005")
    public static TypeUpdateWork check(TypeUpdateWork w) {
        if (accepted(w.aid(), w.program())) {
            return w;
        }
        return w.withFirstMessage(TypeUpdateMessages.INVALID_KEY_PRESSED);
    }

    /**
     * The 'simulate initial entry' EVALUATE (COTRTUPC.cbl:405-419): a finished or cancelled action sends the next key
     * press back to the blank search screen by setting CDEMO-PGM-ENTER and TTUP-DETAILS-NOT-FETCHED.
     */
    @BusinessRule("BR-COTRTUPC-008")
    public static TypeUpdateWork resetIfFinished(TypeUpdateWork w) {
        TypeUpdateCommarea p = w.program();
        boolean reset = (w.aid() == TypeUpdateKey.PF12 && (p.is(TypeUpdateState.SHOW_DETAILS)
                        || p.is(TypeUpdateState.CREATE_NEW_RECORD) || p.is(TypeUpdateState.DETAILS_NOT_FOUND)))
                || p.is(TypeUpdateState.CHANGES_OKAYED_AND_DONE)
                || p.is(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR) || p.is(TypeUpdateState.CHANGES_OKAYED_BUT_FAILED)
                || (p.is(TypeUpdateState.CHANGES_BACKED_OUT) && p.oldDetailsEmpty())
                || p.is(TypeUpdateState.DELETE_DONE)
                || p.is(TypeUpdateState.DELETE_FAILED);
        if (!reset) {
            return w;
        }
        return w.withCommon(w.common().withPgmContext(CardDemoCommarea.PGM_ENTER)).withState(TypeUpdateState.NOT_FETCHED);
    }

    private static boolean isDeleteInProgress(TypeUpdateCommarea p) {
        return p.is(TypeUpdateState.CONFIRM_DELETE) || p.is(TypeUpdateState.START_DELETE)
                || p.is(TypeUpdateState.DELETE_DONE) || p.is(TypeUpdateState.DELETE_FAILED);
    }
}
