package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;

/**
 * Port to CARDDEMO.TRANSACTION_TYPE as COTRTLIC uses it: every call answers with the Db2 SQLCODE the program tests.
 * Each statement is its own unit of work, which is what the program's SYNCPOINT after a successful update or
 * delete, and CICS RETURN after everything else, amount to.
 */
public interface TransactionTypeList {

    /** 9998-PRIMING-QUERY: SELECT 1 FROM SYSIBM.SYSDUMMY1. */
    SqlOutcome primingQuery();

    /** 9100-CHECK-FILTERS: SELECT COUNT(1) with the cursors' filter predicates. */
    RowCount countMatching(CursorFilter filter);

    /** C-TR-TYPE-FORWARD: {@code TR_TYPE >= startKey ... ORDER BY TR_TYPE}, at most {@code limit} fetches. */
    CursorPage readForward(String startKey, CursorFilter filter, int limit);

    /** C-TR-TYPE-BACKWARD: {@code TR_TYPE < startKey ... ORDER BY TR_TYPE DESC}, at most {@code limit} fetches. */
    CursorPage readBackward(String startKey, CursorFilter filter, int limit);

    /** 9200-UPDATE-RECORD: UPDATE ... SET TR_DESCRIPTION WHERE TR_TYPE. */
    SqlOutcome executeUpdate(TransactionType row);

    /** 9300-DELETE-RECORD: DELETE ... WHERE TR_TYPE. */
    SqlOutcome executeDelete(String typeCode);
}
