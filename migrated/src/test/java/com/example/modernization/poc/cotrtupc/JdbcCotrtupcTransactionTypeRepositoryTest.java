package com.example.modernization.poc.cotrtupc;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.cotrtupc.CotrtupcTransactionTypeRepository.Fetch;
import com.example.modernization.poc.cotrtupc.CotrtupcTransactionTypeRepository.SqlResult;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@EnabledIfEnvironmentVariable(named = "CARDDEMO_IT_DB_URL", matches = ".+")
class JdbcCotrtupcTransactionTypeRepositoryTest {

    JdbcClient jdbc;
    JdbcCotrtupcTransactionTypeRepository repo;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(System.getenv("CARDDEMO_IT_DB_URL"), "ubuntu", "");
        Flyway flyway = Flyway.configure().dataSource(ds).locations("classpath:db/migration").cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
        jdbc = JdbcClient.create(ds);
        repo = new JdbcCotrtupcTransactionTypeRepository(jdbc);
        jdbc.sql("INSERT INTO transaction_type (tr_type, tr_description) VALUES ('01', :d)")
                .param("d", CotrtupcTest.pad("Purchase", 50)).update();
        jdbc.sql("INSERT INTO transaction_type (tr_type, tr_description) VALUES ('02', 'Payment')").update();
        jdbc.sql("INSERT INTO transaction_type_category (trc_type_code, trc_type_category, trc_cat_data) "
                + "VALUES ('02', '0001', 'Cash payment')").update();
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 select returns the stored description and +100 when absent")
    void select() {
        Fetch f = repo.selectByType("01");
        assertThat(f.result().sqlcode()).isZero();
        assertThat(f.row().trType()).isEqualTo("01");
        assertThat(f.row().trDescription()).isEqualTo(CotrtupcTest.pad("Purchase", 50));
        assertThat(repo.selectByType("77").result().sqlcode()).isEqualTo(100);
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 update +100 when absent, insert -803 on duplicate, description kept padded to 50")
    void updateAndInsert() {
        assertThat(repo.updateDescription("77", CotrtupcTest.pad("New", 50)).sqlcode()).isEqualTo(100);
        assertThat(repo.insert("77", CotrtupcTest.pad("New", 50)).sqlcode()).isZero();
        assertThat(jdbc.sql("SELECT length(tr_description) FROM transaction_type WHERE tr_type = '77'")
                .query(Integer.class).single()).isEqualTo(50);
        SqlResult dup = repo.insert("77", "x");
        assertThat(dup.sqlcode()).isEqualTo(-803);
        assertThat(dup.sqlerrmc()).isEqualTo(InMemoryCotrtupcTransactionTypeRepository.DUPLICATE_MESSAGE);
        assertThat(repo.updateDescription("01", CotrtupcTest.pad("Purchases", 50)).sqlcode()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-017 delete is -532 while category rows reference the type, +100 when absent")
    void delete() {
        SqlResult fk = repo.deleteByType("02");
        assertThat(fk.sqlcode()).isEqualTo(-532);
        assertThat(fk.sqlerrmc()).isEqualTo(InMemoryCotrtupcTransactionTypeRepository.FK_MESSAGE);
        assertThat(repo.deleteByType("01").sqlcode()).isZero();
        assertThat(repo.deleteByType("01").sqlcode()).isEqualTo(100);
    }

    @Test
    @DisplayName("BR-COTRTUPC-016 BR-COTRTUPC-008 screen flow against PostgreSQL: add, update and delete")
    void screenFlowAgainstPostgres() {
        CotrtupcTest.Terminal t = new CotrtupcTest.Terminal(new Cotrtupc(repo, CotrtupcTest.CLOCK));
        t.arriveFrom(CotrtupcTest.fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "5");
        assertThat(t.st().changeAction).isEqualTo("X");
        t.press(Aid.PF5);
        t.press(Aid.ENTER, "TRTYDSC", "Cash advance");
        t.press(Aid.PF5);
        assertThat(t.f("INFOMSG")).isEqualTo(CotrtupcTest.COMMITTED_INFO);
        assertThat(repo.selectByType("05").row().trDescription()).isEqualTo(CotrtupcTest.pad("Cash advance", 50));

        t.press(Aid.ENTER);
        t.press(Aid.ENTER, "TRTYPCD", "05");
        t.press(Aid.PF4);
        t.press(Aid.PF4);
        assertThat(t.f("INFOMSG")).isEqualTo(CotrtupcTest.DELETED_INFO);
        assertThat(repo.selectByType("05").result().sqlcode()).isEqualTo(100);

        t.press(Aid.ENTER);
        t.press(Aid.ENTER, "TRTYPCD", "02");
        t.press(Aid.PF4);
        t.press(Aid.PF4);
        assertThat(t.st().changeAction).isEqualTo("8");
        assertThat(t.f("ERRMSG")).startsWith("Please delete associated child records first:SQLCODE : -532: F");
    }
}
