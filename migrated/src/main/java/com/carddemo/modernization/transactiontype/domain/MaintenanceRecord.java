package com.carddemo.modernization.transactiontype.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * One INPFILE record of COBTUPDT, exactly as read (COBTUPDT.cbl:71-77): a 1-byte action, a 2-byte type code and a
 * 50-byte description. Nothing is trimmed or validated (BR-COBTUPDT-005).
 */
public record MaintenanceRecord(String action, String typeCode, String description) {

    public static final int LENGTH = 53;

    @BusinessRule("BR-COBTUPDT-001")
    public MaintenanceRecord {
        requireLength(action, 1, "action");
        requireLength(typeCode, 2, "type code");
        requireLength(description, 50, "description");
    }

    /** The record as the DISPLAY of WS-INPUT-REC shows it (COBTUPDT.cbl:105). */
    public String image() {
        return action + typeCode + description;
    }

    private static void requireLength(String value, int length, String what) {
        if (value == null || value.length() != length) {
            throw new IllegalArgumentException(what + " must be " + length + " characters: [" + value + "]");
        }
    }
}
