package com.example.carddemo.poc.maintenance.adapter.jdbc;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.maintenance.application.TransactionTypeTable;
import com.example.carddemo.poc.maintenance.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import javax.sql.DataSource;

/**
 * TRANSACTION_TYPE of V2__poc_transaction_types.sql with Db2's unit-of-work behaviour under DSN RUN: one
 * transaction for the whole run, a failed statement rolled back on its own, a commit when the run ends normally
 * and a rollback when it does not.
 *
 * <p>PostgreSQL reports errors as SQLSTATEs, the legacy log prints Db2 SQLCODEs. Only codes the export itself tests
 * are translated (+100 and -532, see {@link #sqlcodeOf}); any other failure is an open question in
 * MIGRATION_NOTES.md and stops the run instead of printing an invented code.
 */
public final class JdbcTransactionTypeTable implements TransactionTypeTable, AutoCloseable {

    /** Db2 SQLCODE for a delete blocked by a RESTRICT foreign key, tested at COTRTUPC.cbl:1638 and COTRTLIC.cbl:1914. */
    static final int DELETE_RESTRICTED = -532;
    private static final String FOREIGN_KEY_VIOLATION = "23503";

    private final Connection connection;
    private boolean committed;

    private JdbcTransactionTypeTable(Connection connection) {
        this.connection = connection;
    }

    public static JdbcTransactionTypeTable open(DataSource dataSource) {
        try {
            Connection c = dataSource.getConnection();
            c.setAutoCommit(false);
            return new JdbcTransactionTypeTable(c);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot connect to the TRANSACTION_TYPE database", e);
        }
    }

    @Override
    public SqlOutcome executeInsert(TransactionType row) {
        return execute("INSERT INTO transaction_type (tr_type, tr_description) VALUES (?, ?)", row.code(), row.description());
    }

    @Override
    public SqlOutcome executeUpdate(TransactionType row) {
        return execute("UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?", row.description(), row.code());
    }

    @Override
    public SqlOutcome executeDelete(String typeCode) {
        return execute("DELETE FROM transaction_type WHERE tr_type = ?", typeCode);
    }

    /** Normal end of the run (STOP RUN under DSN RUN). */
    @BusinessRule("BR-COBTUPDT-011")
    public void commit() {
        try {
            connection.commit();
            committed = true;
        } catch (SQLException e) {
            throw new IllegalStateException("commit of the run failed", e);
        }
    }

    @Override
    public void close() {
        try {
            if (!committed) {
                connection.rollback();
            }
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("cannot close the TRANSACTION_TYPE connection", e);
        }
    }

    @BusinessRule("BR-COBTUPDT-011")
    private SqlOutcome execute(String sql, String... values) {
        Savepoint before = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setString(i + 1, values[i]);
            }
            int rows = ps.executeUpdate();
            connection.releaseSavepoint(before);
            return rows == 0 ? SqlOutcome.notFound() : SqlOutcome.success();
        } catch (SQLException e) {
            rollbackTo(before);
            return new SqlOutcome(sqlcodeOf(e));
        }
    }

    static int sqlcodeOf(SQLException e) {
        if (FOREIGN_KEY_VIOLATION.equals(e.getSQLState())) {
            return DELETE_RESTRICTED;
        }
        throw new UnmappedSqlStateException(e);
    }

    private Savepoint savepoint() {
        try {
            return connection.setSavepoint();
        } catch (SQLException e) {
            throw new IllegalStateException("cannot set a savepoint", e);
        }
    }

    private void rollbackTo(Savepoint savepoint) {
        try {
            connection.rollback(savepoint);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot roll back the failed statement", e);
        }
    }
}
