package com.carddemo.modernization.transactiontypelist.adapter.jdbc;

/**
 * A database failure whose Db2 SQLCODE the legacy source does not name, so no SQLCODE is invented for it
 * (MIGRATION_NOTES OQ-6-1). It ends the task like an abend: the facade backs out the unit of work.
 */
public final class TypeListDatabaseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TypeListDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
