package com.carddemo.modernization.transactiontype.application;

import com.carddemo.modernization.transactiontype.domain.SqlOutcome;

/**
 * The three statements COBTUPDT runs against CARDDEMO.TRANSACTION_TYPE (COBTUPDT.cbl:137-148, 171-175, 201-204).
 * Each call is one statement inside the run's unit of work: a failing statement reports its SQLCODE and leaves the
 * earlier changes in place, as Db2 does (BR-COBTUPDT-013).
 */
public interface TransactionTypeStore {

    SqlOutcome saveNew(String typeCode, String description);

    SqlOutcome saveDescription(String typeCode, String description);

    SqlOutcome removeType(String typeCode);
}
