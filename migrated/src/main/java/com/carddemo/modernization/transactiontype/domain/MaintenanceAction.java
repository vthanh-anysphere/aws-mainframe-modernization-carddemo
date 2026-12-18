package com.carddemo.modernization.transactiontype.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.Optional;

/** The EVALUATE INPUT-REC-TYPE branches of 1003-TREAT-RECORD (COBTUPDT.cbl:110-129). */
public enum MaintenanceAction {
    ADD("A"),
    UPDATE("U"),
    DELETE("D"),
    COMMENT("*");

    private final String code;

    MaintenanceAction(String code) {
        this.code = code;
    }

    /** Exact, case-sensitive match on column 1; anything else is WHEN OTHER (BR-COBTUPDT-004). */
    @BusinessRule({"BR-COBTUPDT-002", "BR-COBTUPDT-003", "BR-COBTUPDT-004"})
    public static Optional<MaintenanceAction> of(String code) {
        for (MaintenanceAction a : values()) {
            if (a.code.equals(code)) {
                return Optional.of(a);
            }
        }
        return Optional.empty();
    }
}
