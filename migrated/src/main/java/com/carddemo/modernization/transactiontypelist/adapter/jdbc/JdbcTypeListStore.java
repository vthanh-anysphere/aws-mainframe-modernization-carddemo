package com.carddemo.modernization.transactiontypelist.adapter.jdbc;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontypelist.application.TypeListCursor;
import com.carddemo.modernization.transactiontypelist.application.TypeListOpened;
import com.carddemo.modernization.transactiontypelist.application.TypeListUnitOfWork;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCount;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCriteria;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.Optional;

/**
 * The SQL of COTRTLIC against carddemo.transaction_type (PostgreSQL, V2__poc_transaction_type.sql), one connection
 * per CTLI task. Autocommit is off; {@link #syncpoint()} commits. Every statement runs under its own savepoint, so
 * a failed statement is undone on its own, as Db2 does, and the task can go on to show its message.
 *
 * <p>Only the SQLCODEs the legacy source names are produced: +100 for no row and -532 for a delete blocked by a
 * foreign key (SQLSTATE 23503, COTRTLIC.cbl:1918). Any other failure, -911 included, throws
 * {@link TypeListDatabaseException} (MIGRATION_NOTES OQ-6-1, OQ-6-4-TypeList).
 *
 * <p>Ordering and comparisons use {@code COLLATE "C"}, byte order of the code points. Db2 for z/OS orders CHAR
 * columns by EBCDIC, where letters sort before digits; the schema holds two-digit codes (OQ-6-1-TypeList).
 * {@code LIKE ... ESCAPE ''} switches off PostgreSQL's default backslash escape, which Db2 does not have
 * (OQ-6-2-TypeList).
 */
@BusinessRule("BR-COTRTLIC-032")
public final class JdbcTypeListStore implements TypeListUnitOfWork {

    static final String SQLSTATE_FOREIGN_KEY = "23503";
    static final int SQLCODE_DELETE_RESTRICTED = -532;

    static final String PROBE_SQL = "SELECT 1";

    private static final String FILTERS = """
             AND ((CAST(? AS CHAR(1)) = '1' AND tr_type = CAST(? AS CHAR(2))) OR CAST(? AS CHAR(1)) <> '1')
             AND ((CAST(? AS CHAR(1)) = '1' AND tr_description LIKE TRIM(CAST(? AS VARCHAR(52))) ESCAPE '')
                  OR CAST(? AS CHAR(1)) <> '1')
            """;

    static final String COUNT_SQL = "SELECT COUNT(1) FROM carddemo.transaction_type WHERE 1 = 1" + FILTERS;

    static final String FORWARD_SQL = "SELECT tr_type, tr_description FROM carddemo.transaction_type"
            + " WHERE tr_type COLLATE \"C\" >= CAST(? AS CHAR(2))" + FILTERS + " ORDER BY tr_type COLLATE \"C\"";

    static final String BACKWARD_SQL = "SELECT tr_type, tr_description FROM carddemo.transaction_type"
            + " WHERE tr_type COLLATE \"C\" < CAST(? AS CHAR(2))" + FILTERS + " ORDER BY tr_type COLLATE \"C\" DESC";

    static final String UPDATE_SQL = "UPDATE carddemo.transaction_type SET tr_description = ? WHERE tr_type = CAST(? AS CHAR(2))";

    static final String DELETE_SQL = "DELETE FROM carddemo.transaction_type WHERE tr_type = CAST(? AS CHAR(2))";

    private final Connection connection;

    private JdbcTypeListStore(Connection connection) {
        this.connection = connection;
    }

    public static JdbcTypeListStore open(TypeListDbSettings settings) {
        try {
            Connection connection = DriverManager.getConnection(settings.url(), settings.user(), settings.password());
            try {
                connection.setAutoCommit(false);
            } catch (SQLException e) {
                connection.close();
                throw e;
            }
            return new JdbcTypeListStore(connection);
        } catch (SQLException e) {
            throw new TypeListDatabaseException("cannot connect to the transaction type database", e);
        }
    }

    @Override
    @BusinessRule("BR-COTRTLIC-025")
    public TypeListSqlStatus probe() {
        Savepoint savepoint = savepoint();
        try (PreparedStatement statement = connection.prepareStatement(PROBE_SQL); ResultSet rs = statement.executeQuery()) {
            rs.next();
            release(savepoint);
            return TypeListSqlStatus.OK;
        } catch (SQLException e) {
            throw failure(savepoint, "priming query", e);
        }
    }

    @Override
    @BusinessRule("BR-COTRTLIC-008")
    public TypeListCount countMatching(TypeListCriteria criteria) {
        Savepoint savepoint = savepoint();
        try (PreparedStatement statement = connection.prepareStatement(COUNT_SQL)) {
            bindFilters(statement, 1, criteria);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                int count = rs.getInt(1);
                release(savepoint);
                return TypeListCount.of(count);
            }
        } catch (SQLException e) {
            throw failure(savepoint, "filter count", e);
        }
    }

    @Override
    @BusinessRule({"BR-COTRTLIC-006", "BR-COTRTLIC-007", "BR-COTRTLIC-019"})
    public TypeListOpened openForward(TypeListCriteria criteria, String startKey) {
        return openCursor(FORWARD_SQL, criteria, startKey);
    }

    @Override
    @BusinessRule({"BR-COTRTLIC-006", "BR-COTRTLIC-007", "BR-COTRTLIC-020"})
    public TypeListOpened openBackward(TypeListCriteria criteria, String startKey) {
        return openCursor(BACKWARD_SQL, criteria, startKey);
    }

    private TypeListOpened openCursor(String sql, TypeListCriteria criteria, String startKey) {
        Savepoint savepoint = savepoint();
        PreparedStatement statement = null;
        try {
            statement = connection.prepareStatement(sql);
            statement.setString(1, startKey);
            bindFilters(statement, 2, criteria);
            ResultSet rs = statement.executeQuery();
            return new TypeListOpened(TypeListSqlStatus.OK, new JdbcTypeListCursor(statement, rs, savepoint));
        } catch (SQLException e) {
            closeQuietly(statement, e);
            throw failure(savepoint, "cursor open", e);
        }
    }

    @Override
    @BusinessRule({"BR-COTRTLIC-016", "BR-COTRTLIC-017"})
    public TypeListSqlStatus saveDescription(String typeCode, String description) {
        return change(UPDATE_SQL, "update", description, typeCode);
    }

    @Override
    @BusinessRule({"BR-COTRTLIC-013", "BR-COTRTLIC-014"})
    public TypeListSqlStatus discard(String typeCode) {
        return change(DELETE_SQL, "delete", typeCode);
    }

    private TypeListSqlStatus change(String sql, String what, String... values) {
        Savepoint savepoint = savepoint();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) {
                statement.setString(i + 1, values[i]);
            }
            int rows = statement.executeUpdate();
            release(savepoint);
            return rows == 0 ? TypeListSqlStatus.NOT_FOUND : TypeListSqlStatus.OK;
        } catch (SQLException e) {
            Optional<TypeListSqlStatus> mapped = namedStatus(e);
            if (mapped.isEmpty()) {
                throw failure(savepoint, what, e);
            }
            rollbackTo(savepoint, e);
            return mapped.get();
        }
    }

    /** The SQLCODE the legacy names for this failure, if it names one. */
    static Optional<TypeListSqlStatus> namedStatus(SQLException e) {
        if (SQLSTATE_FOREIGN_KEY.equals(e.getSQLState())) {
            return Optional.of(new TypeListSqlStatus(SQLCODE_DELETE_RESTRICTED, String.valueOf(e.getMessage())));
        }
        return Optional.empty();
    }

    @Override
    @BusinessRule({"BR-COTRTLIC-003", "BR-COTRTLIC-014", "BR-COTRTLIC-017"})
    public void syncpoint() {
        commit();
    }

    @Override
    public void commit() {
        try {
            connection.commit();
        } catch (SQLException e) {
            throw new TypeListDatabaseException("commit failed", e);
        }
    }

    @Override
    public void rollback() {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new TypeListDatabaseException("rollback failed", e);
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new TypeListDatabaseException("close failed", e);
        }
    }

    private static void bindFilters(PreparedStatement statement, int first, TypeListCriteria criteria) throws SQLException {
        String typeFlag = criteria.typeFlag().hostValue();
        String descFlag = criteria.descFlag().hostValue();
        statement.setString(first, typeFlag);
        statement.setString(first + 1, criteria.typeCdFilter());
        statement.setString(first + 2, typeFlag);
        statement.setString(first + 3, descFlag);
        statement.setString(first + 4, criteria.descFilter());
        statement.setString(first + 5, descFlag);
    }

    private Savepoint savepoint() {
        try {
            return connection.setSavepoint();
        } catch (SQLException e) {
            throw new TypeListDatabaseException("cannot set a savepoint", e);
        }
    }

    private void release(Savepoint savepoint) throws SQLException {
        connection.releaseSavepoint(savepoint);
    }

    private void rollbackTo(Savepoint savepoint, SQLException cause) {
        try {
            connection.rollback(savepoint);
        } catch (SQLException e) {
            cause.addSuppressed(e);
            throw new TypeListDatabaseException("cannot roll back to the statement savepoint", cause);
        }
    }

    private TypeListDatabaseException failure(Savepoint savepoint, String what, SQLException e) {
        rollbackTo(savepoint, e);
        return new TypeListDatabaseException(what + " failed with SQLSTATE " + e.getSQLState(), e);
    }

    private static void closeQuietly(PreparedStatement statement, SQLException cause) {
        if (statement == null) {
            return;
        }
        try {
            statement.close();
        } catch (SQLException e) {
            cause.addSuppressed(e);
        }
    }

    /** C-TR-TYPE-FORWARD or C-TR-TYPE-BACKWARD while open; its savepoint is released at CLOSE. */
    private final class JdbcTypeListCursor implements TypeListCursor {

        private final PreparedStatement statement;
        private final ResultSet rows;
        private final Savepoint savepoint;

        JdbcTypeListCursor(PreparedStatement statement, ResultSet rows, Savepoint savepoint) {
            this.statement = statement;
            this.rows = rows;
            this.savepoint = savepoint;
        }

        @Override
        public TypeListFetched fetch() {
            try {
                if (!rows.next()) {
                    return TypeListFetched.failed(TypeListSqlStatus.NOT_FOUND);
                }
                return TypeListFetched.row(rows.getString(1), rows.getString(2));
            } catch (SQLException e) {
                closeQuietly(statement, e);
                throw failure(savepoint, "cursor fetch", e);
            }
        }

        @Override
        public TypeListSqlStatus close() {
            try {
                statement.close();
                release(savepoint);
                return TypeListSqlStatus.OK;
            } catch (SQLException e) {
                throw failure(savepoint, "cursor close", e);
            }
        }
    }
}
