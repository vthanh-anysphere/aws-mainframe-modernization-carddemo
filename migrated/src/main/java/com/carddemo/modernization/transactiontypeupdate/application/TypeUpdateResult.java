package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.shared.domain.AbendData;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateScreen;

/** How a key press of CTTU ends: the screen and the next COMMAREA, a transfer to another program, or an abend. */
public sealed interface TypeUpdateResult {

    /** SEND MAP, then EXEC CICS RETURN TRANSID('CTTU') with both COMMAREA parts (COMMON-RETURN, COTRTUPC.cbl:559-571). */
    record Shown(TypeUpdateScreen screen, CardDemoCommarea commarea, TypeUpdateCommarea programArea) implements TypeUpdateResult {
    }

    /** EXEC CICS SYNCPOINT and XCTL PROGRAM(program) COMMAREA(CARDDEMO-COMMAREA) (COTRTUPC.cbl:453-460). */
    record Transferred(String program, CardDemoCommarea commarea) implements TypeUpdateResult {
    }

    /** ABEND-ROUTINE: SEND FROM(ABEND-DATA) ERASE, then EXEC CICS ABEND ABCODE(ABEND-CODE) (COTRTUPC.cbl:1675-1698). */
    record Abended(AbendData abend) implements TypeUpdateResult {
    }
}
