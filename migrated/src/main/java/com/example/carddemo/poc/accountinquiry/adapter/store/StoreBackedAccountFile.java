package com.example.carddemo.poc.accountinquiry.adapter.store;

import com.example.carddemo.poc.accountinquiry.application.AccountFile;
import com.example.carddemo.poc.accountinquiry.application.AccountRead;
import com.example.carddemo.shared.application.AccountStore;

/**
 * ACCTDAT through the shared account store (ACCTDATA stays the legacy system of record; SCOPE.md). The store
 * answers found or not found only. A store failure is not translated into a CICS RESP/RESP2 pair, because the
 * export holds no DFHRESP values: it propagates and ends the task without the error record (open question).
 */
public final class StoreBackedAccountFile implements AccountFile {

    private final AccountStore store;

    public StoreBackedAccountFile(AccountStore store) {
        this.store = store;
    }

    @Override
    public AccountRead read(long accountId) {
        return store.findById(accountId).<AccountRead>map(AccountRead.Found::new).orElseGet(AccountRead.NotFound::new);
    }
}
