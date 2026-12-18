package com.carddemo.modernization.transactiontypelist.application;

/**
 * The store for one CTLI task. CICS commits the unit of work when the task ends normally (RETURN, XCTL chain end)
 * and backs it out when the task abends; the facade does the same with {@link #commit()} and {@link #rollback()}.
 */
public interface TypeListUnitOfWork extends TypeListStore, AutoCloseable {

    void commit();

    void rollback();

    @Override
    void close();
}
