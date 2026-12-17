package com.example.modernization.poc.cotrtupc;

/**
 * The SQL COTRTUPC issues against CARDDEMO.TRANSACTION_TYPE (COTRTUPC.cbl:1475-1482, 1544-1548,
 * 1597-1602, 1627-1630). Every call reports the Db2 SQLCODE (see poc.common.SqlCode) and the
 * SQLERRMC text the program appends to its messages.
 */
public interface CotrtupcTransactionTypeRepository {

    record SqlResult(int sqlcode, String sqlerrmc) {
        public static final SqlResult OK = new SqlResult(0, "");
        public static final SqlResult NOT_FOUND = new SqlResult(100, "");
    }

    /** DCL-TR-TYPE and DCL-TR-DESCRIPTION-TEXT(1:DCL-TR-DESCRIPTION-LEN) as fetched. */
    record Row(String trType, String trDescription) {}

    record Fetch(SqlResult result, Row row) {}

    /** SELECT TR_TYPE, TR_DESCRIPTION ... WHERE TR_TYPE = :type; +100 when absent. */
    Fetch selectByType(String trType);

    /** UPDATE ... SET TR_DESCRIPTION = :desc WHERE TR_TYPE = :type; +100 when no row matched. */
    SqlResult updateDescription(String trType, String trDescription);

    /** INSERT (TR_TYPE, TR_DESCRIPTION); -803 on a duplicate code. */
    SqlResult insert(String trType, String trDescription);

    /** DELETE ... WHERE TR_TYPE = :type; +100 when no row matched, -532 when category rows reference it. */
    SqlResult deleteByType(String trType);

    /** EXEC CICS SYNCPOINT. */
    void syncpoint();
}
