package com.example.modernization.poc.cotrtlic;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.poc.db.Db2SqlCodes;
import com.example.modernization.shared.record.TransactionTypeRow;
import java.sql.SQLException;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The SQL of COTRTLIC against TRANSACTION_TYPE. Every call returns the Db2-style SQLCODE
 * ({@link Db2SqlCodes}) and the database message text instead of throwing, because the program
 * branches on SQLCODE. Each statement runs in its own auto-committed unit of work: a successful
 * UPDATE/DELETE is followed by EXEC CICS SYNCPOINT in the legacy code, and a failed one changed
 * nothing.
 *
 * <p>Host variables can hold LOW-VALUES, which PostgreSQL text cannot; they are bound with the
 * NUL characters removed. X'00' sorts below every other byte, so {@code >= X'0000'} (all rows)
 * and {@code < X'0000'} (no rows) give the same result as {@code >= ''} and {@code < ''}.
 */
@Repository
public class CotrtlicDao {
    /** The legacy loop fetches at most 7 rows plus one look-ahead row. */
    static final int FORWARD_FETCH_LIMIT = 8;
    static final int BACKWARD_FETCH_LIMIT = 7;

    /**
     * The filter predicates of C-TR-TYPE-FORWARD / C-TR-TYPE-BACKWARD and 9100-CHECK-FILTERS.
     * LIKE has no escape character in Db2; ESCAPE '' keeps user '%', '_' and '\' as typed.
     */
    private static final String FILTERS = """
            ((CAST(? AS CHAR(1)) = '1' AND tr_type = ?) OR (CAST(? AS CHAR(1)) <> '1'))
            AND ((CAST(? AS CHAR(1)) = '1' AND tr_description LIKE TRIM(CAST(? AS VARCHAR(52))) ESCAPE '')
                 OR (CAST(? AS CHAR(1)) <> '1'))""";

    private final JdbcTemplate jdbc;

    public CotrtlicDao(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    public record Outcome(int sqlcode, String dbText) {
        static Outcome ok() {
            return new Outcome(Db2SqlCodes.OK, "");
        }
    }

    public record Count(int sqlcode, String dbText, int count) {}

    /** Result of OPEN plus all rows the program can FETCH (at most the fetch limit). */
    public record CursorRows(int openSqlcode, String dbText, List<TransactionTypeRow> rows) {}

    /** 9998-PRIMING-QUERY: SELECT 1 FROM SYSIBM.SYSDUMMY1. */
    @BusinessRule("BR-COTRTLIC-006")
    public Outcome primingQuery() {
        try {
            jdbc.queryForObject("SELECT 1", Integer.class);
            return Outcome.ok();
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    /** 9100-CHECK-FILTERS. */
    @BusinessRule("BR-COTRTLIC-012")
    public Count countMatching(char typeFlag, String typeFilter, char descFlag, String descFilter) {
        try {
            Integer n = jdbc.queryForObject("SELECT COUNT(1) FROM transaction_type WHERE " + FILTERS,
                    Integer.class, filterArgs(typeFlag, typeFilter, descFlag, descFilter));
            return new Count(Db2SqlCodes.OK, "", n == null ? 0 : n);
        } catch (DataAccessException e) {
            Outcome o = failure(e);
            return new Count(o.sqlcode(), o.dbText(), 0);
        }
    }

    /** C-TR-TYPE-FORWARD: TR_TYPE >= start key, ORDER BY TR_TYPE. */
    @BusinessRule("BR-COTRTLIC-008")
    public CursorRows openForward(String startKey, char typeFlag, String typeFilter, char descFlag, String descFilter) {
        return select("tr_type >= ?", "ASC", FORWARD_FETCH_LIMIT, startKey, typeFlag, typeFilter, descFlag, descFilter);
    }

    /** C-TR-TYPE-BACKWARD: TR_TYPE < start key, ORDER BY TR_TYPE DESC. */
    @BusinessRule("BR-COTRTLIC-016")
    public CursorRows openBackward(String startKey, char typeFlag, String typeFilter, char descFlag, String descFilter) {
        return select("tr_type < ?", "DESC", BACKWARD_FETCH_LIMIT, startKey, typeFlag, typeFilter, descFlag, descFilter);
    }

    /** 9200-UPDATE-RECORD: the description is bound with its full host-variable length. */
    @BusinessRule("BR-COTRTLIC-030")
    public Outcome updateDescription(String trType, String description) {
        return change("UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?", description, trType);
    }

    /** 9300-DELETE-RECORD. */
    @BusinessRule("BR-COTRTLIC-025")
    public Outcome delete(String trType) {
        return change("DELETE FROM transaction_type WHERE tr_type = ?", trType);
    }

    private CursorRows select(String keyPredicate, String order, int limit, String startKey,
            char typeFlag, String typeFilter, char descFlag, String descFilter) {
        Object[] filters = filterArgs(typeFlag, typeFilter, descFlag, descFilter);
        Object[] args = new Object[filters.length + 1];
        args[0] = bind(startKey);
        System.arraycopy(filters, 0, args, 1, filters.length);
        String sql = "SELECT tr_type, tr_description FROM transaction_type WHERE " + keyPredicate
                + " AND " + FILTERS + " ORDER BY tr_type COLLATE \"C\" " + order + " LIMIT " + limit;
        try {
            List<TransactionTypeRow> rows = jdbc.query(sql,
                    (rs, n) -> new TransactionTypeRow(rs.getString(1), rs.getString(2)), args);
            return new CursorRows(Db2SqlCodes.OK, "", rows);
        } catch (DataAccessException e) {
            Outcome o = failure(e);
            return new CursorRows(o.sqlcode(), o.dbText(), List.of());
        }
    }

    private Outcome change(String sql, Object... args) {
        Object[] bound = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            bound[i] = bind((String) args[i]);
        }
        try {
            int n = jdbc.update(sql, bound);
            return n == 0 ? new Outcome(Db2SqlCodes.NOT_FOUND, "") : Outcome.ok();
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    private static Object[] filterArgs(char typeFlag, String typeFilter, char descFlag, String descFilter) {
        String tf = bind(String.valueOf(typeFlag));
        String df = bind(String.valueOf(descFlag));
        return new Object[] {tf, bind(typeFilter), tf, df, bind(descFilter), df};
    }

    private static String bind(String hostVariable) {
        return hostVariable == null ? null : hostVariable.replace("\u0000", "");
    }

    private static Outcome failure(DataAccessException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException sql) {
                return new Outcome(Db2SqlCodes.from(sql), String.valueOf(sql.getMessage()));
            }
        }
        return new Outcome(Db2SqlCodes.OTHER, String.valueOf(e.getMessage()));
    }
}
