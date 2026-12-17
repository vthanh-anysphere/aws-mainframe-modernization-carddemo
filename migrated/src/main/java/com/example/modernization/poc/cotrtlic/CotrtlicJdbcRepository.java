package com.example.modernization.poc.cotrtlic;

import com.example.modernization.poc.common.SqlCode;
import com.example.modernization.shared.BusinessRule;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL translation of the COTRTLIC SQL (COTRTLIC.cbl:338-368, 1803-1815, 1846-1850, 1900-1903,
 * CSDB2RPY.cpy:23-28). The cursors keep the Db2 predicates and host-variable flags verbatim; the
 * ORDER BY uses the byte collation of the COLLATE "C" columns. A cursor is read with a
 * ResultSetExtractor that stops after {@code maxRows} rows, like the program's FETCH loop.
 */
@Repository
public class CotrtlicJdbcRepository implements CotrtlicRepository {

    static final String FILTER_PREDICATES = """
               AND ((:typeFlag = '1'
               AND   tr_type = CAST(:typeCdFilter AS CHAR(2)))
               OR   (:typeFlag <> '1'))
               AND ((:descFlag = '1'
               AND   tr_description LIKE TRIM(:typeDescFilter))
               OR   (:descFlag <> '1'))
            """;

    static final String FORWARD_SQL = """
            SELECT tr_type, tr_description
              FROM transaction_type
             WHERE tr_type >= CAST(:startKey AS CHAR(2))
            """ + FILTER_PREDICATES + """
             ORDER BY tr_type COLLATE "C"
            """;

    static final String BACKWARD_SQL = """
            SELECT tr_type, tr_description
              FROM transaction_type
             WHERE tr_type < CAST(:startKey AS CHAR(2))
            """ + FILTER_PREDICATES + """
             ORDER BY tr_type COLLATE "C" DESC
            """;

    static final String COUNT_SQL = """
            SELECT COUNT(1)
              FROM transaction_type
             WHERE ((:typeFlag = '1'
                   AND tr_type = CAST(:typeCdFilter AS CHAR(2)))
                   OR :typeFlag <> '1')
               AND ((:descFlag = '1'
                   AND tr_description LIKE TRIM(:typeDescFilter))
                   OR :descFlag <> '1')
            """;

    static final String UPDATE_SQL =
            "UPDATE transaction_type SET tr_description = :description WHERE tr_type = CAST(:trType AS CHAR(2))";

    static final String DELETE_SQL = "DELETE FROM transaction_type WHERE tr_type = CAST(:trType AS CHAR(2))";

    private final JdbcClient jdbc;

    public CotrtlicJdbcRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @BusinessRule("BR-COTRTLIC-006")
    public int primingQuery() {
        try {
            jdbc.sql("SELECT 1").query(Integer.class).single();
            return SqlCode.OK;
        } catch (DataAccessException e) {
            return SqlCode.from(e);
        }
    }

    @Override
    @BusinessRule("BR-COTRTLIC-009")
    @BusinessRule("BR-COTRTLIC-011")
    public CountResult countWithFilters(Filters f) {
        try {
            Long n = bind(jdbc.sql(COUNT_SQL), f).query(Long.class).single();
            return new CountResult(SqlCode.OK, n == null ? 0 : n);
        } catch (DataAccessException e) {
            return new CountResult(SqlCode.from(e), 0);
        }
    }

    @Override
    @BusinessRule("BR-COTRTLIC-013")
    @BusinessRule("BR-COTRTLIC-014")
    public CursorResult readForward(String startKey, Filters f, int maxRows) {
        return readCursor(FORWARD_SQL, startKey, f, maxRows);
    }

    @Override
    @BusinessRule("BR-COTRTLIC-016")
    @BusinessRule("BR-COTRTLIC-017")
    public CursorResult readBackward(String startKey, Filters f, int maxRows) {
        return readCursor(BACKWARD_SQL, startKey, f, maxRows);
    }

    @Override
    @BusinessRule("BR-COTRTLIC-031")
    @BusinessRule("BR-COTRTLIC-032")
    public int updateDescription(String trType, String description) {
        if (trType.indexOf(CobolText.LOW) >= 0) {
            return SqlCode.NOT_FOUND;
        }
        try {
            int n = jdbc.sql(UPDATE_SQL).param("description", description).param("trType", trType).update();
            return n == 0 ? SqlCode.NOT_FOUND : SqlCode.OK;
        } catch (DataAccessException e) {
            return SqlCode.from(e);
        }
    }

    @Override
    @BusinessRule("BR-COTRTLIC-025")
    public int delete(String trType) {
        if (trType.indexOf(CobolText.LOW) >= 0) {
            return SqlCode.NOT_FOUND;
        }
        try {
            int n = jdbc.sql(DELETE_SQL).param("trType", trType).update();
            return n == 0 ? SqlCode.NOT_FOUND : SqlCode.OK;
        } catch (DataAccessException e) {
            return SqlCode.from(e);
        }
    }

    private CursorResult readCursor(String sql, String startKey, Filters f, int maxRows) {
        try {
            List<TypeRow> rows = bind(jdbc.sql(sql), f)
                    .param("startKey", keyParam(startKey))
                    .query(rs -> {
                        List<TypeRow> list = new ArrayList<>();
                        while (list.size() < maxRows && rs.next()) {
                            list.add(new TypeRow(rs.getString(1), rs.getString(2)));
                        }
                        return list;
                    });
            int end = rows.size() < maxRows ? SqlCode.NOT_FOUND : SqlCode.OK;
            return new CursorResult(SqlCode.OK, rows, end, SqlCode.OK);
        } catch (DataAccessException e) {
            return CursorResult.openFailed(SqlCode.from(e));
        }
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec spec, Filters f) {
        return spec.param("typeFlag", f.typeFlag())
                .param("typeCdFilter", f.typeCdFilter())
                .param("descFlag", f.descFlag())
                .param("typeDescFilter", f.typeDescFilter());
    }

    /** X'00' sorts below every code in both EBCDIC and "C" order; PostgreSQL text cannot carry it. */
    private static String keyParam(String key) {
        return key.replace(String.valueOf(CobolText.LOW), "");
    }
}
