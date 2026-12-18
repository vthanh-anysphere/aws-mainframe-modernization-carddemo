package com.carddemo.modernization.transactiontypeupdate.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKeys;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateMachine;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateMessages;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateScreen;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import java.util.List;
import java.util.NavigableMap;
import java.util.Objects;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.statistics.Statistics;

/**
 * Random conversations of a 3270 user with CTTU (protected fields come back as shown, unprotected ones as typed),
 * against a table where 01 has category rows, 03 is always locked for update and deleted by someone else just before
 * each delete, 04 cannot be read, 02 cannot be deleted and 06 has no such trap. After every key press the invariants of the statechart (modernization/statecharts/cotrtupc.md) hold.
 */
class TypeUpdateStatefulPropertyTest {

    private static final List<String> CODES = List.of("01", "02", "03", "03", "04", "06", "06", "07", "5 ", "AB", "00", "  ", "* ", ".5", "-2");
    private static final List<String> DESCRIPTIONS = List.of("Purchase", "PURCHASE", "New text", "Bad-text", "   ", "Fees 2", "*");

    record Step(TypeUpdateKey key, int code, int description) {
    }

    /** One key press: the state and table before it, and its result. */
    record Observed(Step step, TypeUpdateResult.Shown before, NavigableMap<String, String> rowsBefore, TypeUpdateResult after,
            NavigableMap<String, String> rowsAfter) {

        TypeUpdateState from() {
            return before.programArea().state();
        }

        TypeUpdateKey key() {
            return step.key().stored();
        }
    }

    @FunctionalInterface
    interface Invariant {
        void check(Observed o);
    }

    @Provide
    Arbitrary<List<Step>> conversations() {
        Arbitrary<TypeUpdateKey> key = Arbitraries.of(TypeUpdateKey.ENTER, TypeUpdateKey.ENTER, TypeUpdateKey.ENTER, TypeUpdateKey.ENTER,
                TypeUpdateKey.PF4, TypeUpdateKey.PF4, TypeUpdateKey.PF5, TypeUpdateKey.PF5, TypeUpdateKey.PF12, TypeUpdateKey.PF3, TypeUpdateKey.PF16,
                TypeUpdateKey.PF17, TypeUpdateKey.CLEAR, TypeUpdateKey.PF7);
        Arbitrary<Integer> code = Arbitraries.integers().between(-1, CODES.size() - 1);
        Arbitrary<Integer> description = Arbitraries.integers().between(-1, DESCRIPTIONS.size() - 1);
        return Combinators.combine(key, code, description).as(Step::new).list().ofMinSize(1).ofMaxSize(40);
    }

    private static void converse(List<Step> steps, Invariant invariant) {
        TypeUpdateMemoryStore store = new TypeUpdateMemoryStore().with("01", "Purchase").with("02", "Payment").with("03", "Credit")
                .with("04", "Refund").with("06", "Fee").referencedByCategories("01").lockedForUpdate("03").deletedFirstElsewhere("03").unreadable("04").undeletable("02");
        TypeUpdateTransaction tx = new TypeUpdateTransaction(store, () -> TypeUpdateTerminal.NOW);
        TypeUpdateResult last = tx.handle(TypeUpdateRequest.withoutCommarea(TypeUpdateKey.ENTER));
        for (Step step : steps) {
            if (!(last instanceof TypeUpdateResult.Shown)) {
                CardDemoCommarea menu = CardDemoCommarea.initial().withNavigation("CA00", "COADM01C", "CTTU", "COTRTUPC")
                        .withPgmContext(CardDemoCommarea.PGM_ENTER);
                last = tx.handle(TypeUpdateRequest.transferredFrom(TypeUpdateKey.ENTER, menu));
                assertThat(((TypeUpdateResult.Shown) last).programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
            }
            TypeUpdateResult.Shown shown = (TypeUpdateResult.Shown) last;
            TypeUpdateScreen screen = shown.screen();
            String type = step.code() < 0 || !screen.typeCodeEditable() ? screen.typeCode() : CODES.get(step.code());
            String description = step.description() < 0 || !screen.descriptionEditable() ? screen.description()
                    : TypeUpdateText.fit(DESCRIPTIONS.get(step.description()), 50);
            NavigableMap<String, String> rowsBefore = store.rows();
            last = tx.handle(TypeUpdateRequest.keyPress(step.key(), type, description, shown.commarea(), shown.programArea()));
            invariant.check(new Observed(step, shown, rowsBefore, last, store.rows()));
        }
    }

    @Property(tries = 1000)
    @Label("BR-COTRTUPC-001 BR-COTRTUPC-008: every stored state change is a declared transition; K, V and F are never stored")
    void onlyDeclaredTransitions(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> {
            if (o.after() instanceof TypeUpdateResult.Shown s) {
                TypeUpdateState to = s.programArea().state();
                assertThat(TypeUpdateMachine.allows(o.from(), to)).as("%s -> %s on %s", o.from(), to, o.key()).isTrue();
                // BR-COTRTUPC-039 BR-COTRTUPC-026: K is overwritten at once, V is never set, F is never reached
                assertThat(to).isNotIn(TypeUpdateState.INVALID_SEARCH_KEYS, TypeUpdateState.REVIEW_NEW_RECORD,
                        TypeUpdateState.CHANGES_OKAYED_BUT_FAILED);
                assertThat(s.commarea().pgmContext()).isEqualTo(CardDemoCommarea.PGM_REENTER);
                Statistics.collect(to.name());
            }
            if (o.after() instanceof TypeUpdateResult.Abended) {
                // BR-COTRTUPC-034 BR-COTRTUPC-035: abends only leave the states the statechart names
                assertThat(o.from()).isIn(TypeUpdateMachine.abendStates());
                Statistics.collect("ABEND");
            }
        });
        Statistics.coverage(c -> {
            for (String reached : List.of("SHOW_DETAILS", "DETAILS_NOT_FOUND", "CREATE_NEW_RECORD", "CHANGES_NOT_OK",
                    "CHANGES_OK_NOT_CONFIRMED", "CHANGES_OKAYED_AND_DONE", "CHANGES_OKAYED_LOCK_ERROR", "CHANGES_BACKED_OUT",
                    "CONFIRM_DELETE", "START_DELETE", "DELETE_DONE", "DELETE_FAILED", "ABEND")) {
                c.check(reached).count(n -> n > 0);
            }
        });
    }

    @Property(tries = 400)
    @Label("BR-COTRTUPC-022 BR-COTRTUPC-031: the table changes only on F5 with validated changes or F4 on the delete confirmation")
    void tableChangesOnlyOnSaveOrDelete(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> {
            if (!o.rowsBefore().equals(o.rowsAfter())) {
                boolean save = o.key() == TypeUpdateKey.PF5 && o.from() == TypeUpdateState.CHANGES_OK_NOT_CONFIRMED;
                boolean delete = o.key() == TypeUpdateKey.PF4 && o.from() == TypeUpdateState.CONFIRM_DELETE;
                assertThat(save || delete).as("%s on %s", o.key(), o.from()).isTrue();
            }
        });
    }

    @Property(tries = 400)
    @Label("BR-COTRTUPC-024: every description the program writes is 50 characters long")
    void savedDescriptionsAreFiftyLong(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> o.rowsAfter().forEach((type, description) -> {
            if (!Objects.equals(o.rowsBefore().get(type), description)) {
                assertThat(description).hasSize(50);
            }
        }));
    }

    @Property(tries = 400)
    @Label("BR-COTRTUPC-007 BR-COTRTUPC-004: F3 (or F15) always transfers, as CTTU/COTRTUPC, to an administrator menu")
    void exitAlwaysTransfers(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> {
            if (o.key() == TypeUpdateKey.PF3) {
                assertThat(o.after()).isInstanceOf(TypeUpdateResult.Transferred.class);
                TypeUpdateResult.Transferred t = (TypeUpdateResult.Transferred) o.after();
                assertThat(t.commarea().fromTranid()).isEqualTo("CTTU");
                assertThat(t.commarea().fromProgram()).isEqualTo("COTRTUPC");
                assertThat(t.commarea().userType()).isEqualTo(CardDemoCommarea.USER_TYPE_ADMIN);
                assertThat(t.commarea().pgmContext()).isEqualTo(CardDemoCommarea.PGM_ENTER);
            } else {
                assertThat(o.after()).isNotInstanceOf(TypeUpdateResult.Transferred.class);
            }
        });
    }

    @Property(tries = 400)
    @Label("BR-COTRTUPC-005: a rejected key keeps the state and shows 'Invalid key pressed' unless a reset applies")
    void rejectedKeyKeepsState(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> {
            boolean resets = TypeUpdateMachine.resetStates().contains(o.from())
                    || (o.from() == TypeUpdateState.CHANGES_BACKED_OUT && o.before().programArea().oldDetailsEmpty());
            if (!TypeUpdateKeys.accepted(o.key(), o.before().programArea()) && !resets) {
                assertThat(o.from()).isIn(TypeUpdateMachine.invalidKeyStates());
                TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) o.after();
                assertThat(s.programArea().state()).isEqualTo(o.from());
                assertThat(s.screen().errorMessage()).startsWith(TypeUpdateMessages.INVALID_KEY_PRESSED);
            }
        });
    }

    @Property(tries = 200)
    @Label("BR-COTRTUPC-038 BR-COTRTUPC-042: every screen keeps the widths of map CTRTUPA")
    void screensKeepWidths(@ForAll("conversations") List<Step> steps) {
        converse(steps, o -> {
            if (o.after() instanceof TypeUpdateResult.Shown s) {
                assertThat(s.screen().typeCode()).hasSize(TypeUpdateScreen.TYPE_WIDTH);
                assertThat(s.screen().description()).hasSize(TypeUpdateScreen.DESCRIPTION_WIDTH);
                assertThat(s.screen().infoMessage()).hasSize(TypeUpdateScreen.INFO_WIDTH);
                assertThat(s.screen().errorMessage()).hasSize(TypeUpdateScreen.ERROR_WIDTH);
            }
        });
    }
}
