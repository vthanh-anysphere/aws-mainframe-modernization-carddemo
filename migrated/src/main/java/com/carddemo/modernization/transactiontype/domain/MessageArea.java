package com.carddemo.modernization.transactiontype.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * WS-RETURN-MSG PIC X(80) (COBTUPDT.cbl:61-62). It starts as spaces and is never cleared: STRING ... DELIMITED BY
 * SIZE INTO writes from the left and leaves the rest of the area as it was (BR-COBTUPDT-011).
 */
public record MessageArea(String text) {

    public static final int LENGTH = 80;

    public MessageArea {
        if (text == null || text.length() != LENGTH) {
            throw new IllegalArgumentException("message area must be " + LENGTH + " characters");
        }
    }

    public static MessageArea initial() {
        return new MessageArea(" ".repeat(LENGTH));
    }

    @BusinessRule("BR-COBTUPDT-011")
    public MessageArea string(String value) {
        String written = value.length() > LENGTH ? value.substring(0, LENGTH) : value;
        return new MessageArea(written + text.substring(written.length()));
    }
}
