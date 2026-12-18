package com.carddemo.modernization.reference.settlement.application;

import com.carddemo.modernization.reference.settlement.domain.Account;
import java.util.Optional;

/** Port to the account data store (the VSAM file or Db2 table of the legacy transaction, PostgreSQL after phase 4). */
public interface AccountStore {
    Optional<Account> find(String accountId);

    void save(Account account);
}
