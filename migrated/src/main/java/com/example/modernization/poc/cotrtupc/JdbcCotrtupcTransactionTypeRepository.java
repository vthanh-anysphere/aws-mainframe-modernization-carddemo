package com.example.modernization.poc.cotrtupc;

import com.example.modernization.poc.common.SqlCode;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL adapter (Flyway V2 table {@code transaction_type}). Statements run in auto-commit
 * mode, so each successful write is committed on its own; see {@link #syncpoint()}.
 */
@Repository
public class JdbcCotrtupcTransactionTypeRepository implements CotrtupcTransactionTypeRepository {

    private final JdbcClient jdbc;

    public JdbcCotrtupcTransactionTypeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Fetch selectByType(String trType) {
        try {
            Optional<Row> row = jdbc.sql("SELECT tr_type, tr_description FROM transaction_type WHERE tr_type = :trType")
                    .param("trType", trType)
                    .query((rs, n) -> new Row(rs.getString(1), rs.getString(2)))
                    .optional();
            return row.map(r -> new Fetch(SqlResult.OK, r)).orElseGet(() -> new Fetch(SqlResult.NOT_FOUND, null));
        } catch (DataAccessException e) {
            return new Fetch(failure(e), null);
        }
    }

    @Override
    public SqlResult updateDescription(String trType, String trDescription) {
        try {
            int n = jdbc.sql("UPDATE transaction_type SET tr_description = :desc WHERE tr_type = :trType")
                    .param("desc", trDescription)
                    .param("trType", trType)
                    .update();
            return n == 0 ? SqlResult.NOT_FOUND : SqlResult.OK;
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    @Override
    public SqlResult insert(String trType, String trDescription) {
        try {
            jdbc.sql("INSERT INTO transaction_type (tr_type, tr_description) VALUES (:trType, :desc)")
                    .param("trType", trType)
                    .param("desc", trDescription)
                    .update();
            return SqlResult.OK;
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    @Override
    public SqlResult deleteByType(String trType) {
        try {
            int n = jdbc.sql("DELETE FROM transaction_type WHERE tr_type = :trType")
                    .param("trType", trType)
                    .update();
            return n == 0 ? SqlResult.NOT_FOUND : SqlResult.OK;
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    /**
     * No-op: every statement above already committed in auto-commit mode. Legacy issues SYNCPOINT
     * only straight after a successful write (or before XCTL, with nothing pending), and a failed
     * statement changes nothing, so the committed state is the same at every legacy commit point.
     */
    @Override
    public void syncpoint() {
    }

    static SqlResult failure(DataAccessException e) {
        return new SqlResult(SqlCode.from(e), sqlerrmc(e));
    }

    /** SQLERRMC stand-in: the first line of the PostgreSQL message, without its "ERROR: " prefix. */
    static String sqlerrmc(Throwable t) {
        String msg = null;
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException) {
                msg = c.getMessage();
                break;
            }
        }
        if (msg == null) {
            msg = t.getMessage();
        }
        if (msg == null) {
            return "";
        }
        int nl = msg.indexOf('\n');
        if (nl >= 0) {
            msg = msg.substring(0, nl);
        }
        if (msg.startsWith("ERROR: ")) {
            msg = msg.substring("ERROR: ".length());
        }
        return msg;
    }
}
