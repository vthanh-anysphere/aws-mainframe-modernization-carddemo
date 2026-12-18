package com.carddemo.modernization.transactiontypeupdate.adapter.jdbc;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontypeupdate.adapter.cics.TypeUpdateUnitOfWork;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateStoreFailure;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateRow;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.OptionalInt;

/**
 * CARDDEMO.TRANSACTION_TYPE on PostgreSQL for one CTTU task. Db2 keeps the unit of work usable after a failing
 * statement; PostgreSQL aborts the whole transaction, so every statement runs inside its own savepoint and a failure
 * rolls back to it. Nothing is committed until SYNCPOINT ({@link #commit()}) or the facade's normal task end.
 */
@BusinessRule("BR-COTRTUPC-044")
public final class JdbcTypeUpdateStore implements TypeUpdateUnitOfWork {

    private static final String SELECT = "SELECT tr_type, tr_description FROM carddemo.transaction_type WHERE tr_type = ?";
    private static final String UPDATE = "UPDATE carddemo.transaction_type SET tr_description = ? WHERE tr_type = ?";
    private static final String INSERT = "INSERT INTO carddemo.transaction_type (tr_type, tr_description) VALUES (?, ?)";
    private static final String DELETE = "DELETE FROM carddemo.transaction_type WHERE tr_type = ?";

    /** Stands for a driver error without SQLSTATE, so it is never taken for success. */
    static final String NO_SQLSTATE = "none";

    private final Connection connection;

    private JdbcTypeUpdateStore(Connection connection) {
        this.connection = connection;
    }

    public static JdbcTypeUpdateStore open(TypeUpdateDbSettings db) {
        try {
            Connection c = DriverManager.getConnection(db.url(), db.user(), db.password());
            c.setAutoCommit(false);
            return new JdbcTypeUpdateStore(c);
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("cannot connect to " + db.url(), e);
        }
    }

    @Override
    public TypeUpdateRow find(String typeCode) {
        Savepoint savepoint = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(SELECT)) {
            ps.setString(1, typeCode);
            try (ResultSet rs = ps.executeQuery()) {
                TypeUpdateRow row = rs.next() ? TypeUpdateRow.found(rs.getString(1), rs.getString(2))
                        : TypeUpdateRow.without(TypeUpdateSqlResult.notFound());
                connection.releaseSavepoint(savepoint);
                return row;
            }
        } catch (SQLException e) {
            rollbackTo(savepoint);
            return TypeUpdateRow.without(outcomeOf(e));
        }
    }

    @Override
    public TypeUpdateSqlResult saveDescription(String typeCode, String description) {
        return execute(UPDATE, description, typeCode);
    }

    @Override
    public TypeUpdateSqlResult saveNew(String typeCode, String description) {
        return execute(INSERT, typeCode, description);
    }

    @Override
    public TypeUpdateSqlResult purge(String typeCode) {
        return execute(DELETE, typeCode);
    }

    @Override
    public void commit() {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("commit failed", e);
        }
    }

    @Override
    public void backout() {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("rollback failed", e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("close failed", e);
        }
    }

    /** A searched UPDATE or DELETE that touches no row is SQLCODE +100 in Db2. */
    private TypeUpdateSqlResult execute(String sql, String... params) {
        Savepoint savepoint = savepoint();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setString(i + 1, params[i]);
            }
            int rows = ps.executeUpdate();
            connection.releaseSavepoint(savepoint);
            return rows == 0 ? TypeUpdateSqlResult.notFound() : TypeUpdateSqlResult.ok();
        } catch (SQLException e) {
            rollbackTo(savepoint);
            return outcomeOf(e);
        }
    }

    static TypeUpdateSqlResult outcomeOf(SQLException e) {
        String text = firstLine(String.valueOf(e.getMessage()));
        String state = e.getSQLState() == null || e.getSQLState().isEmpty() ? NO_SQLSTATE : e.getSQLState();
        OptionalInt sqlcode = db2Sqlcode(state);
        return sqlcode.isPresent() ? TypeUpdateSqlResult.failed(sqlcode.getAsInt(), text) : TypeUpdateSqlResult.unmapped(state, text);
    }

    /**
     * PostgreSQL SQLSTATE to the Db2 SQLCODE COTRTUPC tests, only where COTRTUPC names the code: 23503 (foreign key
     * violation) to -532 (COTRTUPC.cbl:1638). COTRTUPC does not test -803, so 23505 is not mapped here; deadlock and
     * lock timeout (-911, COTRTUPC.cbl:1561) wait for the DBA to confirm the SQLSTATE (MIGRATION_NOTES OQ-6-1).
     */
    static OptionalInt db2Sqlcode(String sqlstate) {
        return "23503".equals(sqlstate) ? OptionalInt.of(TypeUpdateSqlResult.CHILD_ROWS_EXIST) : OptionalInt.empty();
    }

    private static String firstLine(String message) {
        int nl = message.indexOf('\n');
        return nl < 0 ? message : message.substring(0, nl);
    }

    private Savepoint savepoint() {
        try {
            return connection.setSavepoint();
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("savepoint failed", e);
        }
    }

    private void rollbackTo(Savepoint savepoint) {
        try {
            connection.rollback(savepoint);
        } catch (SQLException e) {
            throw new TypeUpdateStoreFailure("rollback to savepoint failed", e);
        }
    }
}
