package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.domain.AbendData;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput;

/** How a task of CTTU ends. */
public sealed interface ScreenReply {

    /** SEND MAP, then RETURN TRANSID('CTTU') COMMAREA(WS-COMMAREA) (COTRTUPC.cbl:559-571). */
    record SendMap(ScreenOutput screen, CardDemoArea cardDemo, ProgramState state) implements ScreenReply {
    }

    /** SYNCPOINT, then XCTL to the caller (COTRTUPC.cbl:453-460). */
    record Transferred(LegacyHandOff handOff) implements ScreenReply {
    }

    /** ABEND-ROUTINE: SEND FROM(ABEND-DATA), then ABEND ABCODE(ABEND-CODE) (COTRTUPC.cbl:1675-1698). */
    record Abended(AbendData abendData, String abcode) implements ScreenReply {
    }
}
