package com.carddemo.modernization.transactiontypeupdate.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeUpdateMachineTest {

    private static TypeUpdateCommarea in(TypeUpdateState s) {
        return TypeUpdateCommarea.initial().withState(s);
    }

    private static Set<TypeUpdateState> acceptedIn(TypeUpdateKey key) {
        Set<TypeUpdateState> out = EnumSet.noneOf(TypeUpdateState.class);
        for (TypeUpdateState s : TypeUpdateState.values()) {
            if (TypeUpdateKeys.accepted(key, in(s))) {
                out.add(s);
            }
        }
        return out;
    }

    @Test
    @DisplayName("BR-COTRTUPC-005: the keys accepted in each screen state")
    void acceptedKeys() {
        assertThat(acceptedIn(TypeUpdateKey.PF3)).containsExactlyInAnyOrder(TypeUpdateState.values());
        assertThat(acceptedIn(TypeUpdateKey.ENTER)).doesNotContain(TypeUpdateState.CONFIRM_DELETE).hasSize(TypeUpdateState.values().length - 1);
        assertThat(acceptedIn(TypeUpdateKey.PF4)).containsExactlyInAnyOrder(TypeUpdateState.SHOW_DETAILS, TypeUpdateState.CONFIRM_DELETE);
        assertThat(acceptedIn(TypeUpdateKey.PF5)).containsExactlyInAnyOrder(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED,
                TypeUpdateState.DETAILS_NOT_FOUND, TypeUpdateState.CONFIRM_DELETE, TypeUpdateState.START_DELETE,
                TypeUpdateState.DELETE_DONE, TypeUpdateState.DELETE_FAILED);
        assertThat(acceptedIn(TypeUpdateKey.PF12)).containsExactlyInAnyOrder(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED,
                TypeUpdateState.SHOW_DETAILS, TypeUpdateState.DETAILS_NOT_FOUND, TypeUpdateState.CONFIRM_DELETE,
                TypeUpdateState.CREATE_NEW_RECORD);
        for (TypeUpdateKey other : EnumSet.of(TypeUpdateKey.CLEAR, TypeUpdateKey.PA1, TypeUpdateKey.PA2, TypeUpdateKey.PF1,
                TypeUpdateKey.PF7, TypeUpdateKey.PF8, TypeUpdateKey.OTHER)) {
            assertThat(acceptedIn(other)).isEmpty();
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-004: PF13-PF24 are stored as PF1-PF12, other keys as themselves")
    void shiftedKeysStoredAsUnshifted() {
        assertThat(TypeUpdateKey.PF13.stored()).isEqualTo(TypeUpdateKey.PF1);
        assertThat(TypeUpdateKey.PF15.stored()).isEqualTo(TypeUpdateKey.PF3);
        assertThat(TypeUpdateKey.PF24.stored()).isEqualTo(TypeUpdateKey.PF12);
        assertThat(TypeUpdateKey.PF12.stored()).isEqualTo(TypeUpdateKey.PF12);
        assertThat(TypeUpdateKey.ENTER.stored()).isEqualTo(TypeUpdateKey.ENTER);
        assertThat(TypeUpdateKey.OTHER.stored()).isEqualTo(TypeUpdateKey.OTHER);
    }

    @Test
    @DisplayName("BR-COTRTUPC-001 BR-COTRTUPC-039: the statechart stores every 88-level except K, V and F")
    void statechartStates() {
        Set<TypeUpdateState> reached = EnumSet.of(TypeUpdateState.NOT_FETCHED);
        TypeUpdateMachine.transitions().forEach(t -> reached.add(t.to()));
        assertThat(reached).containsExactlyInAnyOrderElementsOf(EnumSet.complementOf(EnumSet.of(TypeUpdateState.INVALID_SEARCH_KEYS,
                TypeUpdateState.REVIEW_NEW_RECORD, TypeUpdateState.CHANGES_OKAYED_BUT_FAILED)));
        String mermaid = TypeUpdateMachine.mermaid();
        assertThat(mermaid).startsWith("stateDiagram-v2");
        TypeUpdateMachine.transitions().forEach(t ->
                assertThat(mermaid).contains(t.from() + " --> " + t.to() + " : " + t.event()));
    }

    @Test
    @DisplayName("BR-COTRTUPC-001: TTUP-CHANGE-ACTION codes, with SPACES also meaning not fetched")
    void stateCodes() {
        assertThat(TypeUpdateState.of(' ')).contains(TypeUpdateState.NOT_FETCHED);
        assertThat(TypeUpdateState.of('\u0000')).contains(TypeUpdateState.NOT_FETCHED);
        assertThat(TypeUpdateState.of('N')).contains(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
        assertThat(TypeUpdateState.of('Z')).isEmpty();
        assertThat(TypeUpdateState.START_DELETE.isDeleteInProgress()).isTrue();
        assertThat(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR.isChangesMade()).isTrue();
    }
}
