package com.example.carddemo.poc.maintenance.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * One 53-character INPFILE record of job MNTTRDB2 (COBTUPDT WS-INPUT-REC): INPUT-REC-TYPE X(1),
 * INPUT-REC-NUMBER X(2), INPUT-REC-DESC X(50). Values are kept exactly as read, blanks included.
 */
@BusinessRule("BR-COBTUPDT-001")
public record MaintenanceRequest(String actionCode, String typeCode, String description) {

    public static final int LENGTH = 53;

    public MaintenanceRequest {
        if (actionCode.length() != 1 || typeCode.length() != 2 || description.length() != 50) {
            throw new IllegalArgumentException("INPUT-REC is X(1) X(2) X(50)");
        }
    }

    /** The record as DISPLAY shows it: all 53 characters. */
    public String asRecord() {
        return actionCode + typeCode + description;
    }

    public Action action() {
        return Action.of(actionCode);
    }
}
