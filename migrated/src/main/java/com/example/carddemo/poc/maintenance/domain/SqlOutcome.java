package com.example.carddemo.poc.maintenance.domain;

/**
 * The SQLCODE a statement left in the SQLCA. COBTUPDT tests only = 0, = +100 and &lt; 0; positive warnings other
 * than +100 fall through every WHEN and are not reported.
 */
public record SqlOutcome(int sqlcode) {

    /** Db2 "row not found", tested at app/app-transaction-type-db2/cbl/COBTUPDT.cbl:160. */
    public static final int NOT_FOUND = 100;

    public static SqlOutcome success() {
        return new SqlOutcome(0);
    }

    public static SqlOutcome notFound() {
        return new SqlOutcome(NOT_FOUND);
    }

    public boolean isSuccess() {
        return sqlcode == 0;
    }

    public boolean isNotFound() {
        return sqlcode == NOT_FOUND;
    }

    public boolean isError() {
        return sqlcode < 0;
    }
}
