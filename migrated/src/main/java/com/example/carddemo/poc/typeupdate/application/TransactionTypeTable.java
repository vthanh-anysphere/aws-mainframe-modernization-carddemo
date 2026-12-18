package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;

/**
 * The embedded SQL of COTRTUPC against CARDDEMO.TRANSACTION_TYPE, one method per statement, each reporting what Db2
 * leaves in the SQLCA. {@link #syncpoint()} is EXEC CICS SYNCPOINT: it commits the task's unit of work.
 */
public interface TransactionTypeTable {

    /** SELECT TR_TYPE, TR_DESCRIPTION ... WHERE TR_TYPE = :code (COTRTUPC.cbl:1475-1482). */
    SelectResult executeSelect(String typeCode);

    /** UPDATE ... SET TR_DESCRIPTION = :description WHERE TR_TYPE = :code (COTRTUPC.cbl:1544-1548). */
    SqlResult executeUpdate(TransactionType row);

    /** INSERT INTO ... (TR_TYPE, TR_DESCRIPTION) (COTRTUPC.cbl:1597-1602). */
    SqlResult executeInsert(TransactionType row);

    /** DELETE ... WHERE TR_TYPE = :code (COTRTUPC.cbl:1627-1630). */
    SqlResult executeDelete(String typeCode);

    void syncpoint();
}
