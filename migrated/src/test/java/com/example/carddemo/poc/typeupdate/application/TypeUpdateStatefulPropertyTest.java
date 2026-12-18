package com.example.carddemo.poc.typeupdate.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.typeupdate.adapter.memory.InMemoryTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.state.Action;
import net.jqwik.api.state.ActionChain;
import net.jqwik.api.state.Transformer;
import net.jqwik.api.statistics.Statistics;

/**
 * Stateful property test of the CTTU conversation: random key presses with random field contents against the real
 * use case, the in-memory table and the 2000-byte COMMAREA round trip. After every task the invariants of the
 * screen-state machine hold.
 */
class TypeUpdateStatefulPropertyTest {

    /** Screen states the program can leave in the COMMAREA with an in-memory table (no -911, no F: BR-COTRTUPC-032). */
    private static final String REACHABLE = "\0XSR9876ENCB";

    /** Send back what the screen shows instead of typing. */
    private static final String SCREEN = "<screen>";

    /** The system under test plus what the invariants need to know about the step just taken. */
    static final class Harness {
        final InMemoryTransactionTypeTable table = InMemoryTransactionTypeTable.seeded();
        final Terminal terminal = new Terminal(table);
        char before = '\0';
        AidKey key = AidKey.DFHENTER;
        List<TransactionType> rowsBefore = table.snapshot();
        ScreenReply reply;

        Harness() {
            // a code with no category rows, so deletes can succeed
            table.executeInsert(new TransactionType("08", "LATE FEE"));
            rowsBefore = table.snapshot();
        }

        void press(AidKey aid, String type, String description) {
            before = reply instanceof ScreenReply.SendMap send ? send.state().action().code() : '\0';
            key = aid;
            rowsBefore = table.snapshot();
            reply = SCREEN.equals(type) ? terminal.press(aid) : terminal.press(aid, type, description);
        }
    }

    static final class PressAction implements Action.Independent<Harness> {
        @Override
        public Arbitrary<Transformer<Harness>> transformer() {
            Arbitrary<AidKey> keys = Arbitraries.of(AidKey.DFHENTER, AidKey.DFHENTER, AidKey.DFHPF4, AidKey.DFHPF5,
                    AidKey.DFHPF12, AidKey.DFHPF3, AidKey.DFHPF6, AidKey.DFHCLEAR, AidKey.DFHPF16, AidKey.DFHPF24);
            // DB2LTTYP.ctl:17-23 codes, an added one, an unknown one and rejected entries
            Arbitrary<String> types = Arbitraries.of(SCREEN, SCREEN, "01", "5", "08", "8", "99", "  ", "*", "A1", "0", ".5");
            Arbitrary<String> descriptions = Arbitraries.of(" ", "NEW DESC", "purchase", "*", "BAD-DESC", "  LATE FEE  ");
            return Combinators.combine(keys, types, descriptions)
                    .as((k, t, d) -> Transformer.mutate(k + " " + (SCREEN.equals(t) ? "<screen>" : "'" + t + "' '" + d + "'"),
                            h -> h.press(k, t, d)));
        }
    }

    @Property(tries = 300)
    @Label("BR-COTRTUPC-003 BR-COTRTUPC-005 BR-COTRTUPC-006 BR-COTRTUPC-028 BR-COTRTUPC-041 BR-COTRTUPC-044 conversation invariants")
    void conversationInvariants(@ForAll("sessions") ActionChain<Harness> chain) {
        chain.withInvariant(h -> {
            if (h.reply == null) {
                return;
            }
            boolean changed = !h.table.snapshot().equals(h.rowsBefore);
            Statistics.label("outcome").collect(h.reply.getClass().getSimpleName() + (changed ? " table changed" : ""));
            if (h.reply instanceof ScreenReply.Abended) {
                assertThat(h.before).as("abend only from states 8 and 9").isIn('8', '9');
                assertThat(changed).isFalse();
                return;
            }
            if (h.reply instanceof ScreenReply.Transferred) {
                assertThat(h.key).isIn(AidKey.DFHPF3, AidKey.DFHPF15);
                return;
            }
            ScreenReply.SendMap send = (ScreenReply.SendMap) h.reply;
            char after = send.state().action().code();
            assertThat(REACHABLE.indexOf(after)).as("state %s", (int) after).isNotNegative();
            if (changed) {
                boolean save = h.key == AidKey.DFHPF5 && h.before == 'N';
                boolean delete = (h.key == AidKey.DFHPF4 || h.key == AidKey.DFHPF16) && h.before == '9';
                assertThat(save || delete).as("table changes only on F5 from N or F4 from 9").isTrue();
            }
            for (TransactionType row : h.table.snapshot()) {
                if (!h.rowsBefore.contains(row)) {
                    assertThat(row.description()).hasSize(50);
                }
            }
            ScreenOutput screen = send.screen();
            boolean f5 = after == 'N' || after == 'X';
            assertThat(screen.fkey05() == ScreenOutput.Attribute.DFHBMASB).isEqualTo(f5);
            assertThat(screen.fkeys() == ScreenOutput.Attribute.DFHBMDAR).isEqualTo(after == '9');
            assertThat(screen.errmsg()).hasSize(78);
            assertThat(screen.infomsg().value()).hasSize(45);
            assertThat(send.cardDemo().isPgmReenter()).isTrue();
        }).run();
    }

    @Provide
    Arbitrary<ActionChain<Harness>> sessions() {
        return ActionChain.startWith(Harness::new).withAction(new PressAction()).withMaxTransformations(25);
    }
}
