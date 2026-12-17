package com.example.modernization.poc.cotrtlic;

import java.util.List;

/**
 * The SQL of COTRTLIC against CARDDEMO.TRANSACTION_TYPE, each call returning the Db2 SQLCODE the
 * program branches on (see {@link com.example.modernization.poc.common.SqlCode}).
 */
public interface CotrtlicRepository {

    /** Db2 SQLCODE for FETCH or CLOSE on a cursor whose OPEN failed. */
    int CURSOR_NOT_OPEN = -501;

    /**
     * Host variables shared by the cursors and the COUNT: WS-EDIT-TYPE-FLAG / WS-EDIT-DESC-FLAG
     * (' ' blank, '0' not ok, '1' valid), WS-TYPE-CD-FILTER X(2) and WS-TYPE-DESC-FILTER X(52).
     */
    record Filters(String typeFlag, String typeCdFilter, String descFlag, String typeDescFilter) {}

    /** DCL-TR-TYPE and DCL-TR-DESCRIPTION-TEXT of one fetched row. */
    record TypeRow(String trType, String trDescription) {}

    record CountResult(int sqlcode, long count) {}

    /**
     * Outcome of OPEN, up to {@code maxRows} successful FETCHes, and CLOSE of one cursor.
     * {@code endSqlcode} is the SQLCODE of the fetch after the last returned row (0 when
     * {@code maxRows} rows were returned).
     */
    record CursorResult(int openSqlcode, List<TypeRow> rows, int endSqlcode, int closeSqlcode) {

        public static CursorResult openFailed(int sqlcode) {
            return new CursorResult(sqlcode, List.of(), CURSOR_NOT_OPEN, CURSOR_NOT_OPEN);
        }

        /** SQLCODE of the n-th FETCH (0-based). */
        public int fetchSqlcode(int n) {
            return n < rows.size() ? 0 : endSqlcode;
        }
    }

    /** 9998-PRIMING-QUERY: SELECT 1 FROM SYSIBM.SYSDUMMY1. */
    int primingQuery();

    /** 9100-CHECK-FILTERS: SELECT COUNT(1) with the filter predicates. */
    CountResult countWithFilters(Filters filters);

    /** C-TR-TYPE-FORWARD: TR_TYPE &gt;= start key, ORDER BY TR_TYPE. */
    CursorResult readForward(String startKey, Filters filters, int maxRows);

    /** C-TR-TYPE-BACKWARD: TR_TYPE &lt; start key, ORDER BY TR_TYPE DESC. */
    CursorResult readBackward(String startKey, Filters filters, int maxRows);

    /** 9200-UPDATE-RECORD: the description is written exactly as given (no trimming). */
    int updateDescription(String trType, String description);

    /** 9300-DELETE-RECORD. */
    int delete(String trType);
}
