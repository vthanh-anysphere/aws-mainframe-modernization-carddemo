package com.example.carddemo.poc.typelist.adapter.jdbc;

import com.example.carddemo.poc.typelist.application.RowCount;
import com.example.carddemo.poc.typelist.application.TransactionTypeList;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * TRANSACTION_TYPE of V2__poc_transaction_types.sql with COTRTLIC's statements. The WHERE clauses keep the legacy
 * host-variable shape; {@code COLLATE "C"} makes ORDER BY and the key comparison byte order, and {@code ESCAPE ''}
 * turns off PostgreSQL's default LIKE escape, which Db2 does not have. Each statement autocommits: the program's
 * units of work never span two statements.
 *
 * <p>Only SQLSTATEs whose Db2 SQLCODE the export shows are translated: 23503 to -532; no row to +100. Anything else
 * throws {@link UnmappedSqlStateException} (open question in MIGRATION_NOTES.md).
 */
public final class JdbcTransactionTypeList implements TransactionTypeList {

    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String VALID = "1";

    static final String FILTERS = " AND ((? = '1' AND tr_type = ?) OR ? <> '1')"
            + " AND ((? = '1' AND tr_description LIKE TRIM(?) ESCAPE '') OR ? <> '1')";
    static final String PRIMING = "SELECT 1";
    static final String COUNT = "SELECT COUNT(1) FROM transaction_type WHERE 1 = 1" + FILTERS;
    static final String FORWARD = "SELECT tr_type, tr_description FROM transaction_type WHERE tr_type COLLATE \"C\" >= ?"
            + FILTERS + " ORDER BY tr_type COLLATE \"C\"";
    static final String BACKWARD = "SELECT tr_type, tr_description FROM transaction_type WHERE tr_type COLLATE \"C\" < ?"
            + FILTERS + " ORDER BY tr_type COLLATE \"C\" DESC";
    static final String UPDATE = "UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?";
    static final String DELETE = "DELETE FROM transaction_type WHERE tr_type = ?";

    private final JdbcTemplate jdbc;

    public JdbcTransactionTypeList(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @Override
    public SqlOutcome primingQuery() {
        return run(c -> {
            try (PreparedStatement ps = c.prepareStatement(PRIMING); ResultSet rs = ps.executeQuery()) {
                return rs.next() ? SqlOutcome.success() : SqlOutcome.notFound();
            }
        });
    }

    @Override
    public RowCount countMatching(CursorFilter filter) {
        return run(c -> {
            try (PreparedStatement ps = c.prepareStatement(COUNT)) {
                bindFilters(ps, 1, filter);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return new RowCount(SqlOutcome.success(), rs.getInt(1));
                }
            }
        });
    }

    @Override
    public CursorPage readForward(String startKey, CursorFilter filter, int limit) {
        return read(FORWARD, startKey, filter, limit);
    }

    @Override
    public CursorPage readBackward(String startKey, CursorFilter filter, int limit) {
        return read(BACKWARD, startKey, filter, limit);
    }

    @Override
    public SqlOutcome executeUpdate(TransactionType row) {
        return change(UPDATE, row.description(), row.code());
    }

    @Override
    public SqlOutcome executeDelete(String typeCode) {
        return change(DELETE, typeCode);
    }

    private CursorPage read(String sql, String startKey, CursorFilter filter, int limit) {
        return run(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, startKey);
                bindFilters(ps, 2, filter);
                ps.setMaxRows(limit);
                List<TransactionType> rows = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rows.size() < limit) {
                        if (!rs.next()) {
                            return new CursorPage(SqlOutcome.success(), rows, SqlOutcome.notFound(), SqlOutcome.success());
                        }
                        rows.add(new TransactionType(rs.getString(1), rs.getString(2)));
                    }
                }
                return new CursorPage(SqlOutcome.success(), rows, SqlOutcome.success(), SqlOutcome.success());
            }
        });
    }

    private SqlOutcome change(String sql, String... values) {
        return run(c -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (int i = 0; i < values.length; i++) {
                    ps.setString(i + 1, values[i]);
                }
                return ps.executeUpdate() == 0 ? SqlOutcome.notFound() : SqlOutcome.success();
            } catch (SQLException e) {
                return new SqlOutcome(sqlcodeOf(e), String.valueOf(e.getMessage()));
            }
        });
    }

    private static void bindFilters(PreparedStatement ps, int first, CursorFilter f) throws SQLException {
        String typeFlag = f.byType() ? VALID : "";
        String descFlag = f.byDescription() ? VALID : "";
        ps.setString(first, typeFlag);
        ps.setString(first + 1, f.typeCode());
        ps.setString(first + 2, typeFlag);
        ps.setString(first + 3, descFlag);
        ps.setString(first + 4, f.descriptionPattern());
        ps.setString(first + 5, descFlag);
    }

    static int sqlcodeOf(SQLException e) {
        if (FOREIGN_KEY_VIOLATION.equals(e.getSQLState())) {
            return SqlOutcome.DELETE_RESTRICTED;
        }
        throw new UnmappedSqlStateException(e);
    }

    @FunctionalInterface
    private interface SqlWork<T> {
        T apply(Connection connection) throws SQLException;
    }

    private <T> T run(SqlWork<T> work) {
        ConnectionCallback<T> callback = c -> {
            try {
                return work.apply(c);
            } catch (SQLException e) {
                throw new UnmappedSqlStateException(e);
            }
        };
        return jdbc.execute(callback);
    }
}
