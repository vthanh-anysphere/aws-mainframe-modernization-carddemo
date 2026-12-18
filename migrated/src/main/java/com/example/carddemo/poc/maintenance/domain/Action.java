package com.example.carddemo.poc.maintenance.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/** EVALUATE INPUT-REC-TYPE in 1003-TREAT-RECORD. Matching is exact: 'a' and ' ' are not 'A'. */
public enum Action {
    ADD("ADDING RECORD"),
    UPDATE("UPDATING RECORD"),
    DELETE("DELETING RECORD"),
    COMMENT("IGNORING COMMENTED LINE"),
    INVALID(null);

    private final String logLine;

    Action(String logLine) {
        this.logLine = logLine;
    }

    @BusinessRule({"BR-COBTUPDT-002", "BR-COBTUPDT-003"})
    public static Action of(String actionCode) {
        return switch (actionCode) {
            case "A" -> ADD;
            case "U" -> UPDATE;
            case "D" -> DELETE;
            case "*" -> COMMENT;
            default -> INVALID;
        };
    }

    /** The line DISPLAYed before the action runs; INVALID displays only its error message. */
    public String logLine() {
        if (logLine == null) {
            throw new IllegalStateException("an invalid action has no log line of its own");
        }
        return logLine;
    }
}
