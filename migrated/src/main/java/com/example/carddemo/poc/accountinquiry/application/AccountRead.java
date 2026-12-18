package com.example.carddemo.poc.accountinquiry.application;

import com.example.carddemo.shared.domain.Account;

/** The EVALUATE WS-RESP-CD after EXEC CICS READ DATASET('ACCTDAT ') (COACCT01.cbl:396-447). */
public sealed interface AccountRead {

    /** DFHRESP(NORMAL). */
    record Found(Account account) implements AccountRead {
    }

    /** DFHRESP(NOTFND). */
    record NotFound() implements AccountRead {
    }

    /** WHEN OTHER, with RESP and RESP2 as returned. */
    record Failed(int resp, int resp2) implements AccountRead {
    }
}
