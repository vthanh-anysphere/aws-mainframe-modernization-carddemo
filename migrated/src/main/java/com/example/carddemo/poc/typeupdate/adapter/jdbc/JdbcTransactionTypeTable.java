package com.example.carddemo.poc.typeupdate.adapter.jdbc;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.typeupdate.adapter.TaskTable;
import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * TRANSACTION_TYPE of V2__poc_transaction_types.sql for one CICS task: one unit of work up to SYNCPOINT, a failed
 * statement rolled back on its own (as Db2 does), and whatever SYNCPOINT has not committed backed out when the task
 * ends. COTRTUPC issues SYNCPOINT right after every successful change, so a normal end has nothing left to commit
 * and the back-out only matters when the task fails.
 *
 * <p>PostgreSQL reports errors as SQLSTATEs, the program tests Db2 SQLCODEs. Only the translation the pilot slice
 * already makes is used (foreign key violation to -532, tested at COTRTUPC.cbl:1638); -911 (COTRTUPC.cbl:1561) and
 * any other failure have no known SQLSTATE in the export, so they raise {@link UnmappedSqlStateException} instead of
 * an invented code (open question in MIGRATION_NOTES.md). The SQLERRM tokens Db2 would return are not known either;
 * a translated error carries an empty SQLERRM.
 */
public final class JdbcTransactionTypeTable implements TaskTable {

    private static final String FOREIGN_KEY_VIOLATION = "23503";

    private final Connection connection;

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
    public SelectResult executeSelect(String typeCode) {
        Savepoint before = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT tr_type, tr_description FROM transaction_type WHERE tr_type = ?")) {
            ps.setString(1, typeCode);
            try (ResultSet rs = ps.executeQuery()) {
                SelectResult result = rs.next()
                        ? SelectResult.found(new TransactionType(rs.getString(1), rs.getString(2)))
                        : SelectResult.notFound();
                connection.releaseSavepoint(before);
                return result;
            }
        } catch (SQLException e) {
            rollbackTo(before);
            return new SelectResult(SqlResult.of(sqlcodeOf(e), ""), Optional.empty());
        }
    }

    @Override
    public SqlResult executeUpdate(TransactionType row) {
        return execute("UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?", row.description(), row.code());
    }

    @Override
    public SqlResult executeInsert(TransactionType row) {
        return execute("INSERT INTO transaction_type (tr_type, tr_description) VALUES (?, ?)", row.code(), row.description());
    }

    @Override
    public SqlResult executeDelete(String typeCode) {
        return execute("DELETE FROM transaction_type WHERE tr_type = ?", typeCode);
    }

    /** EXEC CICS SYNCPOINT. */
    @Override
    @BusinessRule({"BR-COTRTUPC-027", "BR-COTRTUPC-036"})
    public void syncpoint() {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new IllegalStateException("SYNCPOINT failed", e);
        }
    }

    /** End of task: work SYNCPOINT has not committed is backed out. */
    @Override
    public void close() {
        try {
            connection.rollback();
            connection.close();
        } catch (SQLException e) {
            throw new IllegalStateException("cannot close the TRANSACTION_TYPE connection", e);
        }
    }

    private SqlResult execute(String sql, String... values) {
        Savepoint before = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                ps.setString(i + 1, values[i]);
            }
            int rows = ps.executeUpdate();
            connection.releaseSavepoint(before);
            return rows == 0 ? SqlResult.notFound() : SqlResult.success();
        } catch (SQLException e) {
            rollbackTo(before);
            return SqlResult.of(sqlcodeOf(e), "");
        }
    }

    static int sqlcodeOf(SQLException e) {
        if (FOREIGN_KEY_VIOLATION.equals(e.getSQLState())) {
            return SqlResult.DELETE_RESTRICTED;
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
