package com.example.carddemo.poc.maintenance.application;

import com.example.carddemo.poc.maintenance.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;

/**
 * CARDDEMO.TRANSACTION_TYPE as COBTUPDT uses it. Each call is one statement: a failed statement changes nothing,
 * and the statements of a run are committed together when the run ends normally.
 */
public interface TransactionTypeTable {

    SqlOutcome executeInsert(TransactionType row);

    SqlOutcome executeUpdate(TransactionType row);

    SqlOutcome executeDelete(String typeCode);
}
