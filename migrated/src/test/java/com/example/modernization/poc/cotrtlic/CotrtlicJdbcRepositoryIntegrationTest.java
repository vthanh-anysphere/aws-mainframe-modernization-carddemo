package com.example.modernization.poc.cotrtlic;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.poc.common.SqlCode;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.CursorResult;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.Filters;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.TypeRow;
import com.example.modernization.shared.cobol.Pic;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@EnabledIfEnvironmentVariable(named = "CARDDEMO_IT_DB_URL", matches = ".+")
class CotrtlicJdbcRepositoryIntegrationTest {

    static final Filters NO_FILTERS = new Filters(" ", "00", " ", " ".repeat(52));

    private JdbcClient jdbc;
    private CotrtlicJdbcRepository repo;

    @BeforeEach
    void setUp() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(System.getenv("CARDDEMO_IT_DB_URL"), "ubuntu", "");
        Flyway flyway = Flyway.configure().dataSource(ds).locations("classpath:db/migration").cleanDisabled(false).load();
        flyway.clean();
        flyway.migrate();
        jdbc = JdbcClient.create(ds);
        repo = new CotrtlicJdbcRepository(jdbc);

        for (String line : lines("../app/data/ASCII/trantype.txt")) {
            jdbc.sql("INSERT INTO transaction_type (tr_type, tr_description) VALUES (:t, :d)")
                    .param("t", line.substring(0, 2)).param("d", line.substring(2, 52)).update();
        }
        for (String line : lines("../app/data/ASCII/trancatg.txt")) {
            jdbc.sql("INSERT INTO transaction_type_category (trc_type_code, trc_type_category, trc_cat_data)"
                            + " VALUES (:t, :c, :d)")
                    .param("t", line.substring(0, 2)).param("c", line.substring(2, 6))
                    .param("d", line.substring(6, 56)).update();
        }
    }

    private static List<String> lines(String path) throws Exception {
        return Files.readAllLines(Path.of(path), StandardCharsets.US_ASCII).stream()
                .map(l -> l.replace("\r", ""))
                .filter(l -> !l.isEmpty())
                .toList();
    }

    private static List<String> codes(CursorResult r) {
        return r.rows().stream().map(TypeRow::trType).toList();
    }

    @Test
    @DisplayName("BR-COTRTLIC-013 BR-COTRTLIC-014 forward cursor pages in code order with look-ahead")
    void forwardPaging() {
        CursorResult all = repo.readForward("  ", NO_FILTERS, 8);
        assertThat(all.openSqlcode()).isZero();
        assertThat(codes(all)).containsExactly("01", "02", "03", "04", "05", "06", "07");
        assertThat(all.endSqlcode()).isEqualTo(SqlCode.NOT_FOUND);
        assertThat(all.rows().get(0).trDescription()).isEqualTo(Pic.x("Purchase", 50));

        jdbc.sql("INSERT INTO transaction_type VALUES ('08', 'EIGHT'), ('09', 'NINE')").update();
        CursorResult page1 = repo.readForward("  ", NO_FILTERS, 8);
        assertThat(codes(page1)).containsExactly("01", "02", "03", "04", "05", "06", "07", "08");
        assertThat(page1.endSqlcode()).isZero();
        assertThat(codes(repo.readForward("08", NO_FILTERS, 8))).containsExactly("08", "09");
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 backward cursor reads codes below the start key in descending order")
    void backwardPaging() {
        CursorResult r = repo.readBackward("05", NO_FILTERS, 7);
        assertThat(codes(r)).containsExactly("04", "03", "02", "01");
        assertThat(r.endSqlcode()).isEqualTo(SqlCode.NOT_FOUND);
    }

    @Test
    @DisplayName("BR-COTRTLIC-011 BR-COTRTLIC-009 count and cursor apply the type and LIKE filters")
    void filters() {
        assertThat(repo.countWithFilters(new Filters("1", "03", " ", " ".repeat(52))).count()).isEqualTo(1);
        assertThat(repo.countWithFilters(new Filters("1", "99", " ", " ".repeat(52))).count()).isZero();
        Filters desc = new Filters(" ", "00", "1", Pic.x("%ay%", 52));
        assertThat(repo.countWithFilters(desc).count()).isEqualTo(1);
        assertThat(codes(repo.readForward("  ", desc, 8))).containsExactly("02");
        Filters upper = new Filters(" ", "00", "1", Pic.x("%AY%", 52));
        assertThat(repo.countWithFilters(upper).count()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTLIC-032 BR-COTRTLIC-031 update stores the 50-character padded text; missing row is +100")
    void update() {
        assertThat(repo.updateDescription("03", Pic.x("CREDIT ADJ", 50))).isZero();
        assertThat(jdbc.sql("SELECT octet_length(tr_description) FROM transaction_type WHERE tr_type = '03'")
                .query(Integer.class).single()).isEqualTo(50);
        assertThat(repo.updateDescription("99", Pic.x("X", 50))).isEqualTo(SqlCode.NOT_FOUND);
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 delete of a type with categories is restricted (-532); unused type deletes")
    void deleteRestrict() {
        assertThat(repo.delete("01")).isEqualTo(SqlCode.FK_RESTRICT);
        jdbc.sql("INSERT INTO transaction_type VALUES ('99', 'UNUSED')").update();
        assertThat(repo.delete("99")).isZero();
        assertThat(repo.delete("99")).isEqualTo(SqlCode.NOT_FOUND);
        assertThat(repo.primingQuery()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 end to end: D then F10 on a referenced type shows the -532 message")
    void endToEndDeleteRestricted() {
        Cotrtlic program = new Cotrtlic(repo, CotrtlicTest.CLOCK, new CotrtlicDsntiac());
        Response first = program.handle(new Request(Aid.ENTER, Map.of(), null, null, true));
        assertThat(first.fields().get("TRTTYP7")).isEqualTo("07");

        Map<String, String> typed = new LinkedHashMap<>(first.fields());
        typed.put("TRTSEL2", "D");
        Response prompt = program.handle(new Request(Aid.ENTER, typed, first.commarea(), first.programState(), false));
        assertThat(prompt.fields().get("INFOMSG")).isEqualTo(Cotrtlic.INFO_DELETE);

        Response r = program.handle(new Request(Aid.PF10, prompt.fields(), prompt.commarea(),
                prompt.programState(), false));
        assertThat(r.fields().get("ERRMSG"))
                .isEqualTo(Pic.x("Please delete associated child records first: SQLCODE: -532 DSNTIAC CD12", 78));
        assertThat(jdbc.sql("SELECT count(*) FROM transaction_type").query(Integer.class).single()).isEqualTo(7);
    }
}
