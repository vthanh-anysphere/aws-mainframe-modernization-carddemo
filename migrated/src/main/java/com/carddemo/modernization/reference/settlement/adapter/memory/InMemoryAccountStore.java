package com.carddemo.modernization.reference.settlement.adapter.memory;

import com.carddemo.modernization.reference.settlement.application.AccountStore;
import com.carddemo.modernization.reference.settlement.domain.Account;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Test and demo adapter. The production adapter is a repository on the phase 4 PostgreSQL schema. */
public final class InMemoryAccountStore implements AccountStore {

    private final Map<String, Account> accounts = new LinkedHashMap<>();

    @Override
    public synchronized Optional<Account> find(String accountId) {
        return Optional.ofNullable(accounts.get(accountId));
    }

    @Override
    public synchronized void save(Account account) {
        accounts.put(account.accountId(), account);
    }
}
