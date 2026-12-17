package com.example.modernization.poc.cotrtupc;

import com.example.modernization.shared.BusinessRule;

/**
 * WS-THIS-PROGCOMMAREA (COTRTUPC.cbl:294-335): the 105 bytes COTRTUPC appends to CARDDEMO-COMMAREA
 * in its 2000-byte RETURN TRANSID COMMAREA. Values are the legacy bytes ({@code '\0'} = LOW-VALUES),
 * fixed width. Opaque to clients: they echo it back on the next exchange.
 */
@BusinessRule("BR-COTRTUPC-020")
public class CotrtupcState {
    /** TTUP-CHANGE-ACTION X(1): the screen state. */
    public String changeAction = " ";
    /** TTUP-OLD-TTYP-TYPE X(2): code as fetched. */
    public String oldType = Cobol.spaces(2);
    /** TTUP-OLD-TTYP-TYPE-DESC X(50): description as fetched. */
    public String oldDesc = Cobol.spaces(50);
    /** TTUP-NEW-TTYP-TYPE X(2): code as entered and normalised. */
    public String newType = Cobol.spaces(2);
    /** TTUP-NEW-TTYP-TYPE-DESC X(50): description as entered and trimmed. */
    public String newDesc = Cobol.spaces(50);

    public CotrtupcState() {}

    public CotrtupcState(String changeAction, String oldType, String oldDesc, String newType, String newDesc) {
        this.changeAction = changeAction;
        this.oldType = oldType;
        this.oldDesc = oldDesc;
        this.newType = newType;
        this.newDesc = newDesc;
    }

    /** The byte image as it comes back from DFHCOMMAREA(161:105): every field at its PIC width. */
    CotrtupcState normalised() {
        return new CotrtupcState(Cobol.x(changeAction, 1), Cobol.x(oldType, 2), Cobol.x(oldDesc, 50),
                Cobol.x(newType, 2), Cobol.x(newDesc, 50));
    }
}
