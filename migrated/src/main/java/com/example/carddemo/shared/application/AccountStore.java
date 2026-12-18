package com.example.carddemo.shared.application;

import com.example.carddemo.shared.domain.Account;
import java.util.Optional;

/** Read access to the account master (ACCTDATA), keyed by ACCT-ID like the KSDS. */
public interface AccountStore {

    Optional<Account> findById(long accountId);
}
