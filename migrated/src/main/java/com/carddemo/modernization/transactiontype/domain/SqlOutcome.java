package com.carddemo.modernization.transactiontype.domain;

/** The SQLCODE after one statement, as COBTUPDT tests it (COBTUPDT.cbl:151-163, 177-194, 207-225). */
public record SqlOutcome(int sqlcode) {

    public static final SqlOutcome SUCCESS = new SqlOutcome(0);
    /** Row not found; the value is in the legacy source (COBTUPDT.cbl:180, 210). */
    public static final SqlOutcome NOT_FOUND = new SqlOutcome(100);

    public boolean isSuccess() {
        return sqlcode == 0;
    }

    public boolean isNotFound() {
        return sqlcode == NOT_FOUND.sqlcode;
    }

    public boolean isError() {
        return sqlcode < 0;
    }
}
