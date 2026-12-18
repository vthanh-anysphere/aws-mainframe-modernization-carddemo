package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * WS-THIS-PROGCOMMAREA (COTRTUPC.cbl:294-335): the 105 bytes this program appends to the CardDemo COMMAREA so the
 * next pseudo-conversational task can continue. The error line is not part of it.
 */
@BusinessRule({"BR-COTRTUPC-001", "BR-COTRTUPC-003"})
public record ProgramState(ChangeAction action, TypeDetails oldDetails, TypeDetails newDetails) {

    public static final int LENGTH = 1 + 2 * (TypeDetails.TYPE_LENGTH + TypeDetails.DESCRIPTION_LENGTH);

    /** INITIALIZE WS-THIS-PROGCOMMAREA: every byte a space. */
    public static ProgramState initialized() {
        return new ProgramState(ChangeAction.INITIALIZED, TypeDetails.initialized(), TypeDetails.initialized());
    }

    public ProgramState withAction(ChangeAction next) {
        return new ProgramState(next, oldDetails, newDetails);
    }

    public ProgramState withOldDetails(TypeDetails details) {
        return new ProgramState(action, details, newDetails);
    }

    public ProgramState withNewDetails(TypeDetails details) {
        return new ProgramState(action, oldDetails, details);
    }
}
