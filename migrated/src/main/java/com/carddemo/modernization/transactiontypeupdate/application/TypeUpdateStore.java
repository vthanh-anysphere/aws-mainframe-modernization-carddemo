package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateRow;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;

/**
 * The statements COTRTUPC runs against CARDDEMO.TRANSACTION_TYPE, one call per statement inside the task's unit of
 * work: a failing statement reports its SQLCODE and leaves the unit of work usable, as Db2 does. {@link #commit()} is
 * EXEC CICS SYNCPOINT.
 */
@BusinessRule("BR-COTRTUPC-044")
public interface TypeUpdateStore {

    /** 9100-GET-TRANSACTION-TYPE: SELECT TR_TYPE, TR_DESCRIPTION WHERE TR_TYPE = code (COTRTUPC.cbl:1475-1482). */
    TypeUpdateRow find(String typeCode);

    /** 9600-WRITE-PROCESSING: UPDATE ... SET TR_DESCRIPTION WHERE TR_TYPE (COTRTUPC.cbl:1544-1548). */
    TypeUpdateSqlResult saveDescription(String typeCode, String description);

    /** 9700-INSERT-RECORD: INSERT (TR_TYPE, TR_DESCRIPTION) (COTRTUPC.cbl:1597-1602). */
    TypeUpdateSqlResult saveNew(String typeCode, String description);

    /** 9800-DELETE-PROCESSING: DELETE WHERE TR_TYPE (COTRTUPC.cbl:1627-1630). */
    TypeUpdateSqlResult purge(String typeCode);

    /** EXEC CICS SYNCPOINT: commit the unit of work. */
    void commit();
}
