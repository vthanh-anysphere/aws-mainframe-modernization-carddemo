package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * WS-THIS-PROGCOMMAREA (COTRTUPC.cbl:294-335), the 105 bytes COTRTUPC keeps after the 160-byte CARDDEMO-COMMAREA:
 * TTUP-CHANGE-ACTION X(1), TTUP-OLD-TTYP-TYPE X(2), TTUP-OLD-TTYP-TYPE-DESC X(50), TTUP-NEW-TTYP-TYPE X(2),
 * TTUP-NEW-TTYP-TYPE-DESC X(50). Text fields keep their widths, LOW-VALUES included.
 */
@BusinessRule("BR-COTRTUPC-001")
public record TypeUpdateCommarea(char changeAction, String oldType, String oldDescription, String newType, String newDescription) {

    public static final int TYPE_WIDTH = 2;
    public static final int DESCRIPTION_WIDTH = 50;

    public TypeUpdateCommarea {
        if (oldType.length() != TYPE_WIDTH || newType.length() != TYPE_WIDTH
                || oldDescription.length() != DESCRIPTION_WIDTH || newDescription.length() != DESCRIPTION_WIDTH) {
            throw new IllegalArgumentException("COMMAREA fields must keep their PIC widths");
        }
    }

    /** INITIALIZE WS-THIS-PROGCOMMAREA: every field spaces (the VALUE LOW-VALUES clause is not applied). */
    public static TypeUpdateCommarea initial() {
        return new TypeUpdateCommarea(' ', TypeUpdateText.spaces(TYPE_WIDTH), TypeUpdateText.spaces(DESCRIPTION_WIDTH),
                TypeUpdateText.spaces(TYPE_WIDTH), TypeUpdateText.spaces(DESCRIPTION_WIDTH));
    }

    /** The 88 that is true for TTUP-CHANGE-ACTION; a byte outside every 88 is reported as an unexpected state. */
    public TypeUpdateState state() {
        return TypeUpdateState.of(changeAction)
                .orElseThrow(() -> new IllegalStateException("TTUP-CHANGE-ACTION holds no known state"));
    }

    public boolean is(TypeUpdateState s) {
        return TypeUpdateState.of(changeAction).filter(x -> x == s).isPresent();
    }

    public TypeUpdateCommarea withState(TypeUpdateState s) {
        return new TypeUpdateCommarea(s.code(), oldType, oldDescription, newType, newDescription);
    }

    public TypeUpdateCommarea withOld(String type, String description) {
        return new TypeUpdateCommarea(changeAction, type, description, newType, newDescription);
    }

    public TypeUpdateCommarea withNew(String type, String description) {
        return new TypeUpdateCommarea(changeAction, oldType, oldDescription, type, description);
    }

    /** TTUP-OLD-DETAILS (type and description, 52 bytes) equal to LOW-VALUES or SPACES. */
    public boolean oldDetailsEmpty() {
        return TypeUpdateText.isLowValuesOrSpaces(oldType + oldDescription);
    }

    /** TTUP-OLD-TTYP-TYPE equal to LOW-VALUES or SPACES. */
    public boolean oldTypeEmpty() {
        return TypeUpdateText.isLowValuesOrSpaces(oldType);
    }
}
