package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.ListScreenOutput;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.SessionArea;

/** How the task ends: the map and RETURN TRANSID(CTLI) with the COMMAREA, an XCTL, or SEND TEXT and a plain RETURN. */
public sealed interface TypeListReply {

    /** SEND MAP, then COMMON-RETURN with CARDDEMO-COMMAREA and WS-THIS-PROGCOMMAREA. */
    record SendMap(ListScreenOutput screen, SessionArea session, ListState state) implements TypeListReply {
    }

    record Transfer(Handoff handoff) implements TypeListReply {
    }

    /** SEND-LONG-TEXT: the 800-byte WS-LONG-MSG and a RETURN without a COMMAREA, which ends the conversation. */
    record SendText(String text) implements TypeListReply {
    }
}
