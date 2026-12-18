package com.example.carddemo.poc.accountinquiry.application;

/** EXEC CICS SYNCPOINT (COACCT01.cbl:326-328): commits the gets and puts made under syncpoint so far. */
public interface UnitOfWork {

    void commit();
}
