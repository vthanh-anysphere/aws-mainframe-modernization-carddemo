package com.carddemo.modernization.transactiontype.adapter.jdbc;

import com.carddemo.modernization.transactiontype.application.TransactionTypeStore;
import com.carddemo.modernization.transactiontype.domain.SqlOutcome;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;

/**
 * The run's unit of work on PostgreSQL. Db2 keeps the unit of work usable after a failing statement; PostgreSQL
 * aborts the whole transaction, so every statement runs inside its own savepoint and a failure rolls back to it.
 * The run commits once at normal end, as DSN RUN does (harness assumption OQ-5-1).
 */
public final class JdbcTransactionTypeStore implements TransactionTypeStore, AutoCloseable {

    private final Connection connection;

    private JdbcTransactionTypeStore(Connection connection) {
        this.connection = connection;
    }

    public static JdbcTransactionTypeStore open(TransactionTypeDbProperties db) {
        try {
            Connection c = DriverManager.getConnection(db.url(), db.user(), db.password());
            c.setAutoCommit(false);
            return new JdbcTransactionTypeStore(c);
        } catch (SQLException e) {
            throw new IllegalStateException("cannot connect to " + db.url(), e);
        }
    }

    @Override
    public SqlOutcome saveNew(String typeCode, String description) {
        return execute("INSERT INTO carddemo.transaction_type (tr_type, tr_description) VALUES (?, ?)", typeCode, description);
    }

    @Override
    public SqlOutcome saveDescription(String typeCode, String description) {
        return execute("UPDATE carddemo.transaction_type SET tr_description = ? WHERE tr_type = ?", description, typeCode);
    }

    @Override
    public SqlOutcome removeType(String typeCode) {
        return execute("DELETE FROM carddemo.transaction_type WHERE tr_type = ?", typeCode);
    }

    public void commit() {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new IllegalStateException("commit failed", e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("close failed", e);
        }
    }

    private SqlOutcome execute(String sql, String... params) {
        Savepoint savepoint = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setString(i + 1, params[i]);
            }
            int rows = ps.executeUpdate();
            connection.releaseSavepoint(savepoint);
            return rows == 0 ? SqlOutcome.NOT_FOUND : SqlOutcome.SUCCESS;
        } catch (SQLException e) {
            rollbackTo(savepoint);
            return new SqlOutcome(db2Sqlcode(e));
        }
    }

    /**
     * PostgreSQL SQLSTATE to the Db2 SQLCODE the legacy code would see. Only codes named in the legacy source are
     * mapped: -803 duplicate key (app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:203) and -532 delete restricted by a
     * foreign key (app-transaction-type-db2/cbl/COTRTUPC.cbl:1638). Any other failure stops the run (MIGRATION_NOTES
     * OQ-6-1).
     */
    private static int db2Sqlcode(SQLException e) {
        return switch (String.valueOf(e.getSQLState())) {
            case "23505" -> -803;
            case "23503" -> -532;
            default -> throw new IllegalStateException("SQLSTATE " + e.getSQLState() + " has no known Db2 SQLCODE (OQ-6-1)", e);
        };
    }

    private Savepoint savepoint() {
        try {
            return connection.setSavepoint();
        } catch (SQLException e) {
            throw new IllegalStateException("savepoint failed", e);
        }
    }

    private void rollbackTo(Savepoint savepoint) {
        try {
            connection.rollback(savepoint);
        } catch (SQLException e) {
            throw new IllegalStateException("rollback to savepoint failed", e);
        }
    }
}
