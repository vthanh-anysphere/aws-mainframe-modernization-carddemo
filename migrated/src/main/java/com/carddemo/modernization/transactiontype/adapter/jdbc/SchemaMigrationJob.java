package com.carddemo.modernization.transactiontype.adapter.jdbc;

import java.util.List;
import org.flywaydb.core.Flyway;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/** {@code --job=db-migrate}: applies the Flyway migrations in {@code db/migration} to the configured database. */
public final class SchemaMigrationJob implements ApplicationRunner {

    static final String NAME = "db-migrate";

    private final TransactionTypeDbProperties db;

    public SchemaMigrationJob(TransactionTypeDbProperties db) {
        this.db = db;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> jobs = args.getOptionValues("job");
        if (jobs == null || !jobs.contains(NAME)) {
            return;
        }
        Flyway.configure().dataSource(db.url(), db.user(), db.password()).locations("classpath:db/migration").load().migrate();
    }
}
