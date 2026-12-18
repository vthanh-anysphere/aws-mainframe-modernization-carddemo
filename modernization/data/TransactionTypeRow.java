package com.example.modernization.records;

/** DRAFT row of Db2 table CARDDEMO.TRANSACTION_TYPE, generated from app/app-transaction-type-db2/ctl/DB2CREAT.ctl (source of truth). */
public record TransactionTypeRow(
    String trType,  // TR_TYPE CHAR(2)
    String trDescription  // TR_DESCRIPTION VARCHAR(50)
) {}
