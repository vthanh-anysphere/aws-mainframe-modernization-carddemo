package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.transactiontypelist.domain.TypeListCount;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCriteria;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;

/**
 * The SQL COTRTLIC runs against CARDDEMO.TRANSACTION_TYPE, one method per statement, inside the task's unit of
 * work. Every method reports the SQLCODE the legacy tests instead of throwing, so the use case can reproduce each
 * error branch; a store that cannot name the SQLCODE throws (OQ-6-1, OQ-6-4-TypeList).
 */
public interface TypeListStore {

    /** 9998-PRIMING-QUERY: SELECT 1 FROM SYSIBM.SYSDUMMY1 (CSDB2RPY.cpy:21-45). */
    TypeListSqlStatus probe();

    /** 9100-CHECK-FILTERS: SELECT COUNT(1) with the filter predicates (COTRTLIC.cbl:1801-1818). */
    TypeListCount countMatching(TypeListCriteria criteria);

    /** OPEN C-TR-TYPE-FORWARD: TR_TYPE &gt;= start key, filters, ORDER BY TR_TYPE (lines 338-352, 1946-1968). */
    TypeListOpened openForward(TypeListCriteria criteria, String startKey);

    /** OPEN C-TR-TYPE-BACKWARD: TR_TYPE &lt; start key, filters, ORDER BY TR_TYPE DESC (lines 354-368, 2001-2024). */
    TypeListOpened openBackward(TypeListCriteria criteria, String startKey);

    /** 9200-UPDATE-RECORD: UPDATE ... SET TR_DESCRIPTION WHERE TR_TYPE (lines 1850-1854). */
    TypeListSqlStatus saveDescription(String typeCode, String description);

    /** 9300-DELETE-RECORD: DELETE ... WHERE TR_TYPE (lines 1904-1907). */
    TypeListSqlStatus discard(String typeCode);

    /** EXEC CICS SYNCPOINT: commit the unit of work so far. */
    void syncpoint();
}
