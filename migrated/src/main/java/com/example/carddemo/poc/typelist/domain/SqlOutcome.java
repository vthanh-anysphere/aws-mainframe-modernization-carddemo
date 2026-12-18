package com.example.carddemo.poc.typelist.domain;

/**
 * The SQLCODE a statement left in the SQLCA, with the database's own diagnostic text for the message formatter.
 * COTRTLIC tests only = 0, = +100, = -532, = -911 and &lt; 0; any other value falls into the WHEN OTHER branches.
 */
public record SqlOutcome(int sqlcode, String diagnostics) {

    /** Row not found / end of cursor (COTRTLIC.cbl:1674, 1694, 1861). */
    public static final int NOT_FOUND = 100;
    /** Delete restricted by a dependent row (COTRTLIC.cbl:1914). */
    public static final int DELETE_RESTRICTED = -532;
    /** Deadlock or timeout (COTRTLIC.cbl:1870). */
    public static final int DEADLOCK = -911;

    public SqlOutcome {
        if (diagnostics == null) {
            throw new IllegalArgumentException("diagnostics may be empty but not null");
        }
    }

    public static SqlOutcome success() {
        return new SqlOutcome(0, "");
    }

    public static SqlOutcome notFound() {
        return new SqlOutcome(NOT_FOUND, "");
    }

    public static SqlOutcome of(int sqlcode) {
        return new SqlOutcome(sqlcode, "");
    }

    public boolean isSuccess() {
        return sqlcode == 0;
    }

    public boolean isNotFound() {
        return sqlcode == NOT_FOUND;
    }
}
