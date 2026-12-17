package com.example.modernization.poc.db;

import java.sql.SQLException;

/**
 * Maps PostgreSQL outcomes to the Db2 SQLCODE values the legacy programs test
 * (modernization/data/poc/DATA_MAPPING.md, "Field decisions"). Codes the programs never test
 * are reported as -999, so messages that print the number can differ from Db2 there.
 */
public final class Db2SqlCodes {
    public static final int OK = 0;
    public static final int NOT_FOUND = 100;
    public static final int DUPLICATE_KEY = -803;
    public static final int PARENT_KEY_DELETE = -532;
    public static final int DEADLOCK_OR_TIMEOUT = -911;
    public static final int OTHER = -999;

    private Db2SqlCodes() {}

    public static int fromSqlState(String sqlState) {
        if (sqlState == null) {
            return OTHER;
        }
        return switch (sqlState) {
            case "23505" -> DUPLICATE_KEY;
            case "23503" -> PARENT_KEY_DELETE;
            case "40001", "40P01", "55P03", "57014" -> DEADLOCK_OR_TIMEOUT;
            default -> OTHER;
        };
    }

    public static int from(SQLException e) {
        return fromSqlState(e.getSQLState());
    }
}
