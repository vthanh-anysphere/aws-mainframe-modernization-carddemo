package com.example.modernization.poc.common;

import java.sql.SQLException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;

/**
 * Maps PostgreSQL outcomes back to the Db2 SQLCODEs the legacy programs branch on, so the
 * migrated messages carry the same codes (modernization/data/poc/DATA_MAPPING.md).
 */
public final class SqlCode {
    private SqlCode() {}

    public static final int OK = 0;
    public static final int NOT_FOUND = 100;
    public static final int DUPLICATE_KEY = -803;
    public static final int FK_RESTRICT = -532;
    public static final int DEADLOCK_OR_TIMEOUT = -911;
    public static final int GENERIC_ERROR = -999;

    public static int from(Throwable t) {
        if (t instanceof EmptyResultDataAccessException) {
            return NOT_FOUND;
        }
        String state = sqlState(t);
        if (state == null) {
            return GENERIC_ERROR;
        }
        return switch (state) {
            case "23505" -> DUPLICATE_KEY;
            case "23503" -> FK_RESTRICT;
            case "40001", "40P01", "55P03" -> DEADLOCK_OR_TIMEOUT;
            default -> GENERIC_ERROR;
        };
    }

    private static String sqlState(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException se && se.getSQLState() != null) {
                return se.getSQLState();
            }
            if (c instanceof DataAccessException && c.getCause() == null) {
                return null;
            }
        }
        return null;
    }
}
