package com.example.modernization.poc.cobtupdt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.shared.cobol.Pic;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

@EnabledIfEnvironmentVariable(named = "CARDDEMO_IT_DB_URL", matches = ".+")
class JdbcTransactionTypeMaintenanceIntegrationTest {

    private JdbcClient jdbc;
    private DataSourceTransactionManager txManager;
    private JdbcTransactionTypeMaintenance repo;

    @TempDir
    Path dir;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(System.getenv("CARDDEMO_IT_DB_URL"), "ubuntu", "");
        Flyway flyway = Flyway.configure().dataSource(ds).locations("classpath:db/migration").cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
        jdbc = JdbcClient.create(ds);
        txManager = new DataSourceTransactionManager(ds);
        repo = new JdbcTransactionTypeMaintenance(jdbc, txManager);
        jdbc.sql("INSERT INTO transaction_type VALUES ('01', 'Purchase'), ('02', 'Payment')").update();
        jdbc.sql("INSERT INTO transaction_type_category VALUES ('01', '0001', 'Regular Sales Draft')").update();
    }

    private Map<String, String> table() {
        return jdbc.sql("SELECT tr_type, tr_description FROM transaction_type ORDER BY tr_type")
                .query((rs, n) -> Map.entry(rs.getString(1), rs.getString(2)))
                .list().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    @Test
    @DisplayName("BR-COBTUPDT-003 insert stores the description blank-padded to 50; duplicate gives -803")
    void insert() {
        assertThat(repo.insert("15", "Fee")).isZero();
        assertThat(repo.insert("01", "Again")).isEqualTo(-803);
        assertThat(table()).containsEntry("15", Pic.x("Fee", 50)).containsEntry("01", "Purchase");
    }

    @Test
    @DisplayName("BR-COBTUPDT-004 BR-COBTUPDT-006 update returns 0, or +100 when no row matches")
    void update() {
        assertThat(repo.update("02", "Payment by card")).isZero();
        assertThat(repo.update("99", "x")).isEqualTo(100);
        assertThat(table()).containsEntry("02", Pic.x("Payment by card", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-005 BR-COBTUPDT-006 delete returns 0, +100 when absent, -532 when categories exist")
    void delete() {
        assertThat(repo.delete("02")).isZero();
        assertThat(repo.delete("02")).isEqualTo(100);
        assertThat(repo.delete("01")).isEqualTo(-532);
        assertThat(table()).containsOnlyKeys("01");
    }

    @Test
    @DisplayName("BR-COBTUPDT-008 one transaction: a failed statement is undone alone (savepoint) and the rest commits")
    void failedStatementDoesNotAbortTransaction() {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Cobtupdt.RunResult r = tx.execute(s -> new Cobtupdt(repo).run(List.of(
                "A01Duplicate", "D01", "A10Ten", "U10Ten updated", "D02")));

        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(r.displayLines()).contains("RECORD INSERTED SUCCESSFULLY", "RECORD UPDATED SUCCESSFULLY",
                "RECORD DELETED SUCCESSFULLY");
        assertThat(table()).containsOnlyKeys("01", "10").containsEntry("10", Pic.x("Ten updated", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-001 MNTTRDB2 job end to end against PostgreSQL")
    void jobEndToEnd() throws Exception {
        Path in = dir.resolve("INPFILE");
        Files.writeString(in, Pic.x("*header", 53) + Pic.x("A03Credit", 53) + Pic.x("D01", 53),
                StandardCharsets.ISO_8859_1);
        Path out = dir.resolve("out");
        new MntTrDb2JobRunner(new Cobtupdt(repo), new TransactionTemplate(txManager))
                .run(new DefaultApplicationArguments("--input=" + in, "--output=" + out));

        assertThat(Files.readAllLines(out.resolve("SYSTSPRT.txt"))).containsExactly(
                "OPEN FILE OK",
                "PROCESSING   " + Pic.x("*header", 53),
                "IGNORING COMMENTED LINE",
                "PROCESSING   " + Pic.x("A03Credit", 53),
                "ADDING RECORD",
                "RECORD INSERTED SUCCESSFULLY",
                "PROCESSING   " + Pic.x("D01", 53),
                "DELETING RECORD",
                Pic.x("Error accessing: TRANSACTION_TYPE table. SQLCODE: -532", 80));
        assertThat(Files.readString(out.resolve("RETURN-CODE.txt"))).isEqualTo("4\n");
        assertThat(table()).containsOnlyKeys("01", "02", "03");
    }
}
