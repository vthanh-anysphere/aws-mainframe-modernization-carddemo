package com.example.modernization.records;

/** DRAFT row of Db2 table CARDDEMO.TRANSACTION_TYPE_CATEGORY, generated from app/app-transaction-type-db2/ctl/DB2CREAT.ctl (source of truth). */
public record TransactionTypeCategoryRow(
    String trcTypeCode,  // TRC_TYPE_CODE CHAR(2)
    String trcTypeCategory,  // TRC_TYPE_CATEGORY CHAR(4)
    String trcCatData  // TRC_CAT_DATA VARCHAR(50)
) {}
