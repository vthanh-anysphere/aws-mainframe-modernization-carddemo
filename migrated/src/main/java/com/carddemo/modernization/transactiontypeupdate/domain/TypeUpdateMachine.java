package com.carddemo.modernization.transactiontypeupdate.domain;

import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.ADD;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.ASK_DELETE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.CANCEL_DELETE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.CANCEL_UPDATE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.CODE_REJECTED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.DELETED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.DELETE_FAILED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.DELETE_REFUSED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.EDIT_ACCEPTED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.EDIT_REJECTED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.INVALID_KEY;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.LOOKUP_FOUND;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.LOOKUP_NOT_FOUND;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.NO_CHANGE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.RESET;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.SAVED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEvent.SAVE_LOCKED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_BACKED_OUT;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_NOT_OK;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_OKAYED_AND_DONE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_OKAYED_BUT_FAILED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CHANGES_OK_NOT_CONFIRMED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CONFIRM_DELETE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.CREATE_NEW_RECORD;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.DELETE_DONE;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.DETAILS_NOT_FOUND;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.NOT_FETCHED;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.SHOW_DETAILS;
import static com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState.START_DELETE;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The screen-state machine of COTRTUPC as declared data: every change of TTUP-CHANGE-ACTION from one key press to
 * the next that the legacy flow (COTRTUPC.cbl:405-555, 978-1081, 1531-1662) can make, for any key and any field
 * contents. The use case reproduces the legacy paragraphs; the stateful property test checks every stored state
 * change against {@link #allows}, and {@link #mermaid()} is the statechart evidence. F3 (EXIT) leaves from every
 * state; a reset state (BR-COTRTUPC-008) goes back to the search screen on any other key.
 */
@BusinessRule({"BR-COTRTUPC-001", "BR-COTRTUPC-008"})
public final class TypeUpdateMachine {

    public record Transition(TypeUpdateState from, TypeUpdateEvent event, TypeUpdateState to) {
    }

    /** States after which the next key (other than F3) resets to the search screen; B only without an original record. */
    public static Set<TypeUpdateState> resetStates() {
        return EnumSet.of(CHANGES_OKAYED_AND_DONE, CHANGES_OKAYED_LOCK_ERROR, CHANGES_OKAYED_BUT_FAILED, DELETE_DONE,
                TypeUpdateState.DELETE_FAILED);
    }

    /** States a key press can end abnormally from: a store failure (OQ-6-1) or the unexpected-state abend. */
    public static Set<TypeUpdateState> abendStates() {
        return EnumSet.of(NOT_FETCHED, DETAILS_NOT_FOUND, CHANGES_OK_NOT_CONFIRMED, CONFIRM_DELETE, START_DELETE);
    }

    /** States in which a rejected key re-shows the screen without a state change. */
    public static Set<TypeUpdateState> invalidKeyStates() {
        return EnumSet.of(NOT_FETCHED, DETAILS_NOT_FOUND, SHOW_DETAILS, CREATE_NEW_RECORD, CHANGES_NOT_OK,
                CHANGES_OK_NOT_CONFIRMED, CHANGES_BACKED_OUT, CONFIRM_DELETE, START_DELETE);
    }

    private static List<Transition> declared() {
        return List.of(
            t(NOT_FETCHED, CODE_REJECTED, NOT_FETCHED),
            t(NOT_FETCHED, LOOKUP_FOUND, SHOW_DETAILS),
            t(NOT_FETCHED, LOOKUP_NOT_FOUND, DETAILS_NOT_FOUND),
            t(DETAILS_NOT_FOUND, ADD, CREATE_NEW_RECORD),
            t(DETAILS_NOT_FOUND, LOOKUP_FOUND, SHOW_DETAILS),
            t(DETAILS_NOT_FOUND, LOOKUP_NOT_FOUND, DETAILS_NOT_FOUND),
            t(DETAILS_NOT_FOUND, CODE_REJECTED, NOT_FETCHED),
            t(DETAILS_NOT_FOUND, RESET, NOT_FETCHED),
            t(SHOW_DETAILS, ASK_DELETE, CONFIRM_DELETE),
            t(SHOW_DETAILS, NO_CHANGE, SHOW_DETAILS),
            t(SHOW_DETAILS, EDIT_REJECTED, CHANGES_NOT_OK),
            t(SHOW_DETAILS, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(SHOW_DETAILS, CODE_REJECTED, NOT_FETCHED),
            t(SHOW_DETAILS, RESET, NOT_FETCHED),
            t(CREATE_NEW_RECORD, EDIT_REJECTED, CHANGES_NOT_OK),
            t(CREATE_NEW_RECORD, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(CREATE_NEW_RECORD, RESET, NOT_FETCHED),
            t(CHANGES_NOT_OK, NO_CHANGE, CHANGES_NOT_OK),
            t(CHANGES_NOT_OK, EDIT_REJECTED, CHANGES_NOT_OK),
            t(CHANGES_NOT_OK, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(CHANGES_NOT_OK, CODE_REJECTED, NOT_FETCHED),
            t(CHANGES_OK_NOT_CONFIRMED, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(CHANGES_OK_NOT_CONFIRMED, SAVED, CHANGES_OKAYED_AND_DONE),
            t(CHANGES_OK_NOT_CONFIRMED, SAVE_LOCKED, CHANGES_OKAYED_LOCK_ERROR),
            t(CHANGES_OK_NOT_CONFIRMED, CANCEL_UPDATE, CHANGES_BACKED_OUT),
            t(CHANGES_BACKED_OUT, NO_CHANGE, CHANGES_NOT_OK),
            t(CHANGES_BACKED_OUT, EDIT_REJECTED, CHANGES_NOT_OK),
            t(CHANGES_BACKED_OUT, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(CHANGES_BACKED_OUT, CODE_REJECTED, NOT_FETCHED),
            t(CHANGES_BACKED_OUT, RESET, NOT_FETCHED),
            t(CONFIRM_DELETE, DELETED, DELETE_DONE),
            t(CONFIRM_DELETE, DELETE_REFUSED, START_DELETE),
            t(CONFIRM_DELETE, DELETE_FAILED, TypeUpdateState.DELETE_FAILED),
            t(CONFIRM_DELETE, CANCEL_DELETE, NOT_FETCHED),
            t(CONFIRM_DELETE, CODE_REJECTED, NOT_FETCHED),
            t(CONFIRM_DELETE, EDIT_REJECTED, CHANGES_NOT_OK),
            t(CONFIRM_DELETE, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(START_DELETE, CODE_REJECTED, NOT_FETCHED),
            t(START_DELETE, EDIT_REJECTED, CHANGES_NOT_OK),
            t(START_DELETE, EDIT_ACCEPTED, CHANGES_OK_NOT_CONFIRMED),
            t(CHANGES_OKAYED_AND_DONE, RESET, NOT_FETCHED),
            t(CHANGES_OKAYED_LOCK_ERROR, RESET, NOT_FETCHED),
            t(CHANGES_OKAYED_BUT_FAILED, RESET, NOT_FETCHED),
            t(DELETE_DONE, RESET, NOT_FETCHED),
            t(TypeUpdateState.DELETE_FAILED, RESET, NOT_FETCHED));
    }

    private TypeUpdateMachine() {
    }

    private static Transition t(TypeUpdateState from, TypeUpdateEvent event, TypeUpdateState to) {
        return new Transition(from, event, to);
    }

    /** Every declared transition: the table above, then a rejected key in each state that keeps it. */
    public static List<Transition> transitions() {
        List<Transition> out = new ArrayList<>(declared());
        for (TypeUpdateState s : invalidKeyStates()) {
            out.add(t(s, INVALID_KEY, s));
        }
        return List.copyOf(out);
    }

    /** Whether one key press may change the stored state from {@code from} to {@code to}. */
    public static boolean allows(TypeUpdateState from, TypeUpdateState to) {
        return transitions().stream().anyMatch(x -> x.from() == from && x.to() == to);
    }

    /** A Mermaid stateDiagram of {@link #transitions()}, for the statechart evidence artifact. */
    public static String mermaid() {
        StringBuilder sb = new StringBuilder("stateDiagram-v2\n    [*] --> NOT_FETCHED : START\n");
        for (Transition x : transitions()) {
            sb.append("    ").append(x.from()).append(" --> ").append(x.to()).append(" : ").append(x.event()).append('\n');
        }
        for (TypeUpdateState s : abendStates()) {
            sb.append("    ").append(s).append(" --> [*] : ABEND\n");
        }
        sb.append("    note right of NOT_FETCHED : EXIT (F3) leaves from every state\n");
        return sb.toString();
    }
}
