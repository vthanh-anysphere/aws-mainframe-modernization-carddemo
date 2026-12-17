package com.example.modernization.support;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;

/**
 * One embedded PostgreSQL 16 server per test JVM, migrated with the real Flyway scripts.
 * {@link #fresh()} drops and re-creates the schema so each test starts from V1-V3.
 */
public final class TestDatabase {
    private static EmbeddedPostgres server;

    private TestDatabase() {}

    public static synchronized DataSource fresh() {
        try {
            if (server == null) {
                server = EmbeddedPostgres.builder().start();
            }
            DataSource ds = server.getPostgresDatabase();
            try (Connection c = ds.getConnection(); Statement s = c.createStatement()) {
                s.execute("DROP SCHEMA IF EXISTS public CASCADE; CREATE SCHEMA public;");
            }
            Flyway.configure().dataSource(ds).locations("classpath:db/migration").load().migrate();
            return ds;
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("embedded PostgreSQL failed", e);
        }
    }
}
