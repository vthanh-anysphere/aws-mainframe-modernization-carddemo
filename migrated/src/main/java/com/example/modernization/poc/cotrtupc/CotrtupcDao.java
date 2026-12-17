package com.example.modernization.poc.cotrtupc;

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
 * The four embedded SQL statements of COTRTUPC against TRANSACTION_TYPE (9100, 9600, 9700, 9800).
 * Each call is one statement in its own unit of work: the program commits (SYNCPOINT) after each
 * successful change, and CICS task end commits anything else. Outcomes come back as a Db2 SQLCODE
 * plus the error text that stands in for SQLERRMC.
 */
@Repository
public class CotrtupcDao {
    private final JdbcTemplate jdbc;

    public CotrtupcDao(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    /** SQLCODE, SQLERRMC text (empty when the statement did not fail) and the fetched row, if any. */
    public record Outcome(int sqlcode, String sqlerrmc, TransactionTypeRow row) {
        static Outcome of(int sqlcode) {
            return new Outcome(sqlcode, "", null);
        }
    }

    /** 9100-GET-TRANSACTION-TYPE: SELECT TR_TYPE, TR_DESCRIPTION ... WHERE TR_TYPE = :DCL-TR-TYPE. */
    @BusinessRule({"BR-COTRTUPC-014", "BR-COTRTUPC-044"})
    public Outcome select(String trType) {
        try {
            List<TransactionTypeRow> rows = jdbc.query(
                    "SELECT tr_type, tr_description FROM transaction_type WHERE tr_type = ?",
                    (rs, i) -> new TransactionTypeRow(rs.getString(1), rs.getString(2)), trType);
            return rows.isEmpty() ? Outcome.of(Db2SqlCodes.NOT_FOUND) : new Outcome(Db2SqlCodes.OK, "", rows.get(0));
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    /** 9600-WRITE-PROCESSING: UPDATE ... SET TR_DESCRIPTION = :DCL-TR-DESCRIPTION WHERE TR_TYPE = :DCL-TR-TYPE. */
    @BusinessRule({"BR-COTRTUPC-027", "BR-COTRTUPC-044"})
    public Outcome update(String trType, String description) {
        return change("UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?", description, trType);
    }

    /** 9700-INSERT-RECORD. */
    @BusinessRule({"BR-COTRTUPC-029", "BR-COTRTUPC-044"})
    public Outcome insert(String trType, String description) {
        return change("INSERT INTO transaction_type (tr_type, tr_description) VALUES (?, ?)", trType, description);
    }

    /** 9800-DELETE-PROCESSING. */
    @BusinessRule({"BR-COTRTUPC-034", "BR-COTRTUPC-044"})
    public Outcome delete(String trType) {
        return change("DELETE FROM transaction_type WHERE tr_type = ?", trType);
    }

    private Outcome change(String sql, Object... params) {
        try {
            int rows = jdbc.update(sql, params);
            return Outcome.of(rows == 0 ? Db2SqlCodes.NOT_FOUND : Db2SqlCodes.OK);
        } catch (DataAccessException e) {
            return failure(e);
        }
    }

    private static Outcome failure(DataAccessException e) {
        Throwable cause = e.getMostSpecificCause();
        if (cause instanceof SQLException sql) {
            return new Outcome(Db2SqlCodes.from(sql), errorText(sql.getMessage()), null);
        }
        return new Outcome(Db2SqlCodes.OTHER, errorText(cause.getMessage()), null);
    }

    /** First line of the driver message without the severity prefix, e.g. {@code relation "x" does not exist}. */
    static String errorText(String message) {
        if (message == null) {
            return "";
        }
        String text = message;
        int nl = text.indexOf('\n');
        if (nl >= 0) {
            text = text.substring(0, nl);
        }
        if (text.startsWith("ERROR: ")) {
            text = text.substring("ERROR: ".length());
        }
        return text;
    }
}
