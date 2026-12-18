package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.adapter.memory.InMemoryTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.adapter.web.CommareaCodec;
import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.Alphanumeric;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import java.time.LocalDateTime;

/**
 * A 3270 session on CTTU for tests: each key press is one task, and the COMMAREA goes through the real 2000-byte
 * codec between tasks, as CICS keeps it. {@link #press(AidKey)} sends back what the screen shows; the fields
 * are FSET, so BMS returns them even when protected.
 */
final class Terminal {

    /** A fixed instant for the header: 2026-12-18 09:05:07. */
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 9, 5, 7);

    final TransactionTypeTable table;
    private final MaintainTransactionType program;
    private byte[] commarea = new byte[0];
    private ScreenReply last;

    Terminal() {
        this(InMemoryTransactionTypeTable.seeded());
    }

    Terminal(TransactionTypeTable table) {
        this.table = table;
        this.program = new MaintainTransactionType(table, LegacyHandOff::new, () -> NOW, CommareaCodec.cardDemoLayout());
    }

    /** Starts CTTU with a COMMAREA, as an XCTL from another program does. */
    Terminal startedWith(byte[] area) {
        commarea = area.clone();
        return this;
    }

    ScreenReply press(AidKey aid, String type, String description) {
        ScreenRequest request = new ScreenRequest(CommareaCodec.decode(commarea), aid,
                Alphanumeric.move(type, TypeDetails.TYPE_LENGTH), Alphanumeric.move(description, TypeDetails.DESCRIPTION_LENGTH));
        last = program.handle(request);
        commarea = last instanceof ScreenReply.SendMap send ? CommareaCodec.encode(send.cardDemo(), send.state()) : new byte[0];
        return last;
    }

    ScreenReply press(AidKey aid) {
        if (last instanceof ScreenReply.SendMap send) {
            return press(aid, send.screen().trtypcd().value(), send.screen().trtydsc().value());
        }
        return press(aid, Alphanumeric.lowValues(TypeDetails.TYPE_LENGTH), Alphanumeric.lowValues(TypeDetails.DESCRIPTION_LENGTH));
    }

    ScreenReply.SendMap sent() {
        return (ScreenReply.SendMap) last;
    }

    ScreenOutput screen() {
        return sent().screen();
    }

    ProgramState state() {
        return sent().state();
    }

    char action() {
        return state().action().code();
    }

    CardDemoArea area() {
        return sent().cardDemo();
    }

    String error() {
        return screen().errmsg();
    }

    String info() {
        return screen().infomsg().value();
    }

    byte[] commarea() {
        return commarea.clone();
    }
}
