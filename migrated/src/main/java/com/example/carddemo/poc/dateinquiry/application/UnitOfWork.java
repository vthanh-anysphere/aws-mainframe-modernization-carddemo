package com.example.carddemo.poc.dateinquiry.application;

/** EXEC CICS SYNCPOINT (CODATE01.cbl:275-277): commits the gets and puts made under syncpoint so far. */
public interface UnitOfWork {

    void commit();
}
