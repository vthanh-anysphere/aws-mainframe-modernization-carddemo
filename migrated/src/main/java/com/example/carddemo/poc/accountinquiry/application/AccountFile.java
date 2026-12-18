package com.example.carddemo.poc.accountinquiry.application;

/** EXEC CICS READ DATASET('ACCTDAT ') by the full 11-digit key, without UPDATE (COACCT01.cbl:396-404). */
public interface AccountFile {

    AccountRead read(long accountId);
}
