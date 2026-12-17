package com.example.modernization.poc.coacct01;

import com.example.modernization.shared.account.AccountRepository;
import com.example.modernization.shared.record.AccountRecord;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** ACCTDATA snapshot from the ASCII seed file, keyed by ACCT-ID. */
class InMemoryAccountRepository implements AccountRepository {
    static final Path SEED = Path.of("../app/data/ASCII/acctdata.txt");

    private final Map<Long, AccountRecord> records = new LinkedHashMap<>();
    private RuntimeException failure;

    static InMemoryAccountRepository fromSeed() {
        InMemoryAccountRepository repo = new InMemoryAccountRepository();
        try {
            for (String line : Files.readAllLines(SEED)) {
                if (!line.isBlank()) {
                    AccountRecord r = AccountRecord.fromFixed(line.replace("\r", ""));
                    repo.records.put(r.acctId(), r);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return repo;
    }

    void failWith(RuntimeException e) {
        failure = e;
    }

    int size() {
        return records.size();
    }

    @Override
    public Optional<AccountRecord> findById(long acctId) {
        if (failure != null) {
            throw failure;
        }
        return Optional.ofNullable(records.get(acctId));
    }
}
