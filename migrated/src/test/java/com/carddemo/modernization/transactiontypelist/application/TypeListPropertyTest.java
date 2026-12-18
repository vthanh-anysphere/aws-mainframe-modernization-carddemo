package com.carddemo.modernization.transactiontypelist.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListLiterals;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMessageArea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListPageNumber;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;
import net.jqwik.api.constraints.IntRange;

/** Invariants of the list screen over generated tables, key sequences and row selections. */
class TypeListPropertyTest {

    private static final TypeListKey[] KEYS = {TypeListKey.ENTER, TypeListKey.PF7, TypeListKey.PF8, TypeListKey.PF10, TypeListKey.PF5,
        TypeListKey.CLEAR};

    @Property(tries = 200)
    @Label("BR-COTRTLIC-021 the page number is always one digit; next(9) wraps to 0 and previous(0) leaves 1")
    void pageNumberIsOneDigit(@ForAll @IntRange(min = 0, max = 9) int page) {
        assertThat(TypeListPageNumber.next(page)).isBetween(0, 9).isEqualTo((page + 1) % 10);
        assertThat(TypeListPageNumber.previous(page)).isBetween(0, 9).isEqualTo(Math.abs(page - 1));
    }

    @Property(tries = 100)
    @Label("BR-COTRTLIC-021 BR-COTRTLIC-027 BR-COTRTLIC-029 after any key sequence the reply holds 7 rows and a one-digit page")
    void sevenRowsAndOneDigitPage(@ForAll @IntRange(min = 0, max = 40) int codes, @ForAll("keys") List<TypeListKey> keys) {
        TypeListTerminal t = new TypeListTerminal(TypeListFakeStore.ofCodes(codes));
        t.start();
        for (TypeListKey key : keys) {
            TypeListReply reply = t.press(key);
            TypeListCommarea area = reply.programArea().orElseThrow();
            assertThat(area.rows()).hasSize(TypeListCommarea.PAGE_SIZE);
            assertThat(area.screenNum()).isBetween(0, 9);
            assertThat(reply.screen().orElseThrow().pageno()).hasSize(3);
            assertThat(reply.nextTransid()).isEqualTo(TypeListLiterals.THIS_TRANID);
        }
    }

    @Property(tries = 100)
    @Label("BR-COTRTLIC-024 BR-COTRTLIC-026 the error line is 78 wide, the message area 75, the info line 45")
    void messageWidths(@ForAll @IntRange(min = -999_999, max = 999_999) int sqlcode, @ForAll("texts") String text) {
        TypeListMessageArea msgs = TypeListMessageArea.initial().db2(TypeListLiterals.UPDATE_FAILED, new TypeListSqlStatus(sqlcode, text));
        assertThat(msgs.returnMsg()).hasSize(TypeListMessageArea.RETURN_LENGTH).startsWith("Update failed with SQLCODE:");
        assertThat(msgs.longMsg()).hasSize(TypeListMessageArea.LONG_LENGTH);
        TypeListTerminal t = new TypeListTerminal(TypeListFakeStore.ofCodes(3));
        t.store.openStatus = new TypeListSqlStatus(sqlcode == 0 ? -1 : -Math.abs(sqlcode),
                text);
        t.start();
        assertThat(t.screen().errmsg()).hasSize(78);
        assertThat(t.screen().infomsg().value()).hasSize(45);
    }

    @Property(tries = 150)
    @Label("BR-COTRTLIC-010 the action count is 7 minus blank flags and the selected row is the lowest D or U row")
    void actionCounting(@ForAll("selections") List<String> flags) {
        TypeListTerminal t = new TypeListTerminal(TypeListFakeStore.ofCodes(10));
        t.start();
        for (int i = 0; i < flags.size(); i++) {
            t.select(i + 1, flags.get(i));
        }
        t.press(TypeListKey.ENTER);
        long actions = flags.stream().filter(f -> !f.equals(" ")).count();
        int lowest = 0;
        for (int i = flags.size(); i >= 1; i--) {
            String f = flags.get(i - 1);
            if (f.equals("D") || f.equals("U")) {
                lowest = i;
            }
        }
        TypeListCommarea area = t.last.programArea().orElseThrow();
        assertThat(area.rowSelected()).isEqualTo(lowest);
        if (actions >= 2) {
            assertThat(t.errorLine()).isEqualTo(TypeListLiterals.MORE_THAN_1_ACTION);
        }
        boolean invalid = flags.stream().anyMatch(f -> !f.equals(" ") && !f.equals("D") && !f.equals("U"));
        if (actions == 1 && invalid) {
            assertThat(t.errorLine()).isEqualTo(TypeListLiterals.INVALID_ACTION_CODE);
        }
    }

    @Property(tries = 150)
    @Label("BR-COTRTLIC-013 BR-COTRTLIC-016 BR-COTRTLIC-018 nothing is deleted or updated without PF10 and a pending flag")
    void changesOnlyOnConfirmedPf10(@ForAll("keys") List<TypeListKey> keys, @ForAll @IntRange(min = 1, max = 7) int row,
            @ForAll("actions") String action) {
        TypeListTerminal t = new TypeListTerminal(TypeListFakeStore.ofCodes(10));
        t.start();
        for (TypeListKey key : keys) {
            TypeListCommarea area = t.last.programArea().orElseThrow();
            boolean armed = area.deleteRequested() || area.updateRequested();
            int before = t.store.log.size();
            t.select(row, action).description(row, "Edited " + row);
            t.press(key);
            List<String> statements = t.store.log.subList(before, t.store.log.size());
            boolean changed = statements.stream().anyMatch(s -> s.startsWith("delete") || s.startsWith("update"));
            if (changed) {
                assertThat(key).isEqualTo(TypeListKey.PF10);
                assertThat(armed).isTrue();
            }
        }
    }

    @Provide
    Arbitrary<List<TypeListKey>> keys() {
        return Arbitraries.of(KEYS).list().ofMinSize(1).ofMaxSize(8);
    }

    @Provide
    Arbitrary<String> texts() {
        return Arbitraries.strings().withChars("ABCxyz019 -").ofMaxLength(900);
    }

    @Provide
    Arbitrary<String> actions() {
        return Arbitraries.of("D", "U", " ");
    }

    @Provide
    Arbitrary<List<String>> selections() {
        Arbitrary<String> flag = Arbitraries.frequencyOf(
                Tuple.of(6, Arbitraries.just(" ")),
                Tuple.of(2, Arbitraries.just("D")),
                Tuple.of(2, Arbitraries.just("U")),
                Tuple.of(1, Arbitraries.just("X")));
        return flag.list().ofSize(7);
    }
}
