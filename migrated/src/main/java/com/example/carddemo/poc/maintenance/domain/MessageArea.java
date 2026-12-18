package com.example.carddemo.poc.maintenance.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.EditedPicture;
import java.math.BigDecimal;

/**
 * WS-RETURN-MSG PIC X(80) VALUE SPACES. The program fills it with STRING ... DELIMITED BY SIZE and never clears it,
 * so each message overwrites only as many positions as it has; the rest keeps the earlier text.
 */
public record MessageArea(String text) {

    public static final int LENGTH = 80;
    /** WS-VAR-SQLCODE PIC ----9. */
    private static final EditedPicture SQLCODE = EditedPicture.of("----9");

    public MessageArea {
        if (text.length() != LENGTH) {
            throw new IllegalArgumentException("WS-RETURN-MSG is X(80)");
        }
    }

    public static MessageArea initial() {
        return new MessageArea(" ".repeat(LENGTH));
    }

    @BusinessRule("BR-COBTUPDT-008")
    public MessageArea overlay(String message) {
        String kept = message.length() >= LENGTH ? message.substring(0, LENGTH) : message + text.substring(message.length());
        return new MessageArea(kept);
    }

    public MessageArea invalidAction() {
        return overlay("ERROR: TYPE NOT VALID");
    }

    public MessageArea noRecordsFound() {
        return overlay("No records found.");
    }

    @BusinessRule("BR-COBTUPDT-007")
    public MessageArea databaseError(int sqlcode) {
        return overlay("Error accessing: TRANSACTION_TYPE table. SQLCODE:" + SQLCODE.format(BigDecimal.valueOf(sqlcode)));
    }
}
