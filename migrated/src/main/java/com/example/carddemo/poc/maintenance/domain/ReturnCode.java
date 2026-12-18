package com.example.carddemo.poc.maintenance.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * The RETURN-CODE special register of COBTUPDT. 9999-ABEND moves 4 to it; every EXEC SQL is a CALL that overwrites
 * it with the call's result, so an error followed by any SQL statement leaves 0 at the end of the run.
 */
public record ReturnCode(int value) {

    /** MOVE 4 TO RETURN-CODE in 9999-ABEND (app/app-transaction-type-db2/cbl/COBTUPDT.cbl:232). */
    public static final int ERROR = 4;

    public static ReturnCode initial() {
        return new ReturnCode(0);
    }

    @BusinessRule("BR-COBTUPDT-003")
    public ReturnCode afterError() {
        return new ReturnCode(ERROR);
    }

    @BusinessRule("BR-COBTUPDT-012")
    public ReturnCode afterSqlStatement() {
        return new ReturnCode(0);
    }
}
