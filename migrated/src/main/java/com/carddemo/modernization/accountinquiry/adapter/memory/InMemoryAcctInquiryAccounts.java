package com.carddemo.modernization.accountinquiry.adapter.memory;

import com.carddemo.modernization.shared.application.AcctDataStore;
import com.carddemo.modernization.shared.domain.AccountRecord;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** Test and demo ACCTDAT store keyed by account id. Production reads through the shared JdbcAcctDataStore. */
public final class InMemoryAcctInquiryAccounts implements AcctDataStore {

    private final Map<Long, AccountRecord> accounts = new TreeMap<>();

    public synchronized void store(AccountRecord account) {
        accounts.put(account.acctId(), account);
    }

    @Override
    public synchronized Optional<AccountRecord> findAccount(long acctId) {
        return Optional.ofNullable(accounts.get(acctId));
    }
}
