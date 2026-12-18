package com.carddemo.modernization.transactiontypeupdate.adapter.cics;

import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateStore;

/** The store of one CICS task: commits at SYNCPOINT and normal task end, backs out when the task abends. */
public interface TypeUpdateUnitOfWork extends TypeUpdateStore, AutoCloseable {

    /** Abnormal task end: CICS backs out every change since the last syncpoint. */
    void backout();

    @Override
    void close();
}
