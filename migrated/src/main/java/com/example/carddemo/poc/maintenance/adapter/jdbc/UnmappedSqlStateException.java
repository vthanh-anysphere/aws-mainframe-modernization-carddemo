package com.example.carddemo.poc.maintenance.adapter.jdbc;

import java.sql.SQLException;

/** A database error whose Db2 SQLCODE the export does not show; see the open questions in MIGRATION_NOTES.md. */
public final class UnmappedSqlStateException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UnmappedSqlStateException(SQLException cause) {
        super("no Db2 SQLCODE is known for SQLSTATE " + cause.getSQLState() + " (open question in MIGRATION_NOTES.md)", cause);
    }
}
