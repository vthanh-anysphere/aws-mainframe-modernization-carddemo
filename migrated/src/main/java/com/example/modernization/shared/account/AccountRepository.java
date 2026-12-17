package com.example.modernization.shared.account;

import com.example.modernization.shared.record.AccountRecord;
import java.util.Optional;

/**
 * Read access to the account master (VSAM ACCTDATA, CICS FILE ACCTDAT). The legacy file stays the
 * system of record (scopes/poc/SCOPE.md), so migrated code only reads accounts through this port.
 */
public interface AccountRepository {
    Optional<AccountRecord> findById(long acctId);
}
