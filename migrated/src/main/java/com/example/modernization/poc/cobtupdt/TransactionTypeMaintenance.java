package com.example.modernization.poc.cobtupdt;

/**
 * The three static SQL statements of COBTUPDT against CARDDEMO.TRANSACTION_TYPE
 * (app/app-transaction-type-db2/cbl/COBTUPDT.cbl:137-148, 171-175, 201-204). Each call returns the
 * Db2 SQLCODE the legacy program branches on (see {@link com.example.modernization.poc.common.SqlCode}):
 * 0 success, +100 no row, -803 duplicate key, -532 delete restricted by a category row.
 * A failing statement must not undo earlier statements of the same unit of work.
 */
public interface TransactionTypeMaintenance {

    /** INSERT (TR_TYPE, TR_DESCRIPTION) VALUES (:INPUT-REC-NUMBER, :INPUT-REC-DESC). */
    int insert(String trType, String trDescription);

    /** UPDATE ... SET TR_DESCRIPTION = :INPUT-REC-DESC WHERE TR_TYPE = :INPUT-REC-NUMBER. */
    int update(String trType, String trDescription);

    /** DELETE ... WHERE TR_TYPE = :INPUT-REC-NUMBER. */
    int delete(String trType);
}
