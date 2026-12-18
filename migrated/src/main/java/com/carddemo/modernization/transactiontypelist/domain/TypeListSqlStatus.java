package com.carddemo.modernization.transactiontypelist.domain;

/**
 * SQLCODE after one statement plus the database's formatted message text, the input of 9999-FORMAT-DB2-MESSAGE
 * (CSDB2RPY.cpy:53-85, where DSNTIAC fills WS-DSNTIAC-FMTD-TEXT). The text is whatever the store reports; the
 * legacy DSNTIAC wording is not reproduced (OQ-6-3-TypeList).
 */
public record TypeListSqlStatus(int sqlcode, String text) {

    public static final TypeListSqlStatus OK = new TypeListSqlStatus(0, "");
    /** SQLCODE +100, named by the legacy at COTRTLIC.cbl:1674, 1694, 1865. */
    public static final TypeListSqlStatus NOT_FOUND = new TypeListSqlStatus(100, "");

    public TypeListSqlStatus {
        text = text == null ? "" : text;
    }

    public boolean isOk() {
        return sqlcode == 0;
    }

    public boolean isNotFound() {
        return sqlcode == 100;
    }
}
