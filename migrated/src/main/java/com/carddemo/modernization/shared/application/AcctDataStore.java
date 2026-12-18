package com.carddemo.modernization.shared.application;

import com.carddemo.modernization.shared.domain.AccountRecord;
import java.util.Optional;

/** Keyed read of the ACCTDAT account store (EXEC CICS READ DATASET('ACCTDAT') RIDFLD(acct id), COACCT01.cbl:394-402). */
public interface AcctDataStore {

    Optional<AccountRecord> findAccount(long acctId);
}
