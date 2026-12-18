package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListScreen;
import java.util.Optional;

/**
 * How the task ended, as a value the facade acts on.
 * <ul>
 * <li>{@link Kind#SEND_MAP}: the map was sent and the task returned with TRANSID CTLI and the 2000-byte COMMAREA
 * (common area plus program area), COMMON-RETURN (COTRTLIC.cbl:899-915).</li>
 * <li>{@link Kind#TRANSFER}: XCTL to {@code program} with only the 160-byte common area (lines 620-623, 648-651);
 * the target program is outside this slice, so it is a navigation value (scope boundary decision {@code facade}).</li>
 * <li>{@link Kind#SEND_TEXT}: SEND TEXT of WS-LONG-MSG then RETURN without TRANSID or COMMAREA: the conversation
 * ends (SEND-LONG-TEXT, lines 2089-2099).</li>
 * </ul>
 */
public record TypeListReply(
        Kind kind,
        Optional<TypeListScreen> screen,
        String program,
        Optional<CardDemoCommarea> commarea,
        Optional<TypeListCommarea> programArea,
        String nextTransid,
        String text) {

    /** The three ways COTRTLIC ends a task. */
    public enum Kind { SEND_MAP, TRANSFER, SEND_TEXT }

    static TypeListReply sendMap(TypeListScreen screen, CardDemoCommarea commarea, TypeListCommarea programArea, String transid) {
        return new TypeListReply(Kind.SEND_MAP, Optional.of(screen), "", Optional.of(commarea), Optional.of(programArea), transid, "");
    }

    static TypeListReply transfer(String program, CardDemoCommarea commarea) {
        return new TypeListReply(Kind.TRANSFER, Optional.empty(), program, Optional.of(commarea), Optional.empty(), "", "");
    }

    static TypeListReply sendText(String text) {
        return new TypeListReply(Kind.SEND_TEXT, Optional.empty(), "", Optional.empty(), Optional.empty(), "", text);
    }
}
