package com.carddemo.modernization.transactiontypeupdate.application;

/**
 * A store failure COTRTUPC has no SQLCODE branch for in the target (a SQLSTATE the legacy does not name, OQ-6-1, or
 * a lost connection). Under CICS it is an abend, which EXEC CICS HANDLE ABEND routes to ABEND-ROUTINE.
 */
public final class TypeUpdateStoreFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TypeUpdateStoreFailure(String message, Throwable cause) {
        super(message, cause);
    }

    public TypeUpdateStoreFailure(String message) {
        super(message);
    }
}
