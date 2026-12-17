package com.example.modernization.poc.cobtupdt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.common.Cobol;
import com.example.modernization.support.TestDatabase;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

class CobtupdtServiceTest {
    @TempDir
    Path dir;

    private DataSource ds;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        ds = TestDatabase.fresh();
        jdbc = new JdbcTemplate(ds);
    }

    private static String rec(String action, String code, String desc) {
        return Cobol.pic(action, 1) + Cobol.pic(code, 2) + Cobol.pic(desc, 50);
    }

    private record Result(int rc, List<String> log) {}

    private Result run(String... records) throws Exception {
        Path in = dir.resolve("INPFILE.DAT");
        Files.writeString(in, String.join("", records), StandardCharsets.US_ASCII);
        StringWriter sw = new StringWriter();
        int rc = new CobtupdtService(ds).run(in, new PrintWriter(sw));
        return new Result(rc, List.of(sw.toString().split("\n", -1)).subList(0, (int) sw.toString().chars().filter(c -> c == '\n').count()));
    }

    private String description(String code) {
        List<String> d = jdbc.queryForList("SELECT tr_description FROM transaction_type WHERE tr_type = ?", String.class, code);
        return d.isEmpty() ? null : d.get(0);
    }

    @Test
    @DisplayName("BR-COBTUPDT-001 records are 53 bytes with no separators, read in file order")
    void br001_fixedRecords() throws Exception {
        Result r = run(rec("A", "08", "FIRST"), rec("A", "09", "SECOND"));
        assertThat(r.log()).containsSubsequence(
                "PROCESSING   " + rec("A", "08", "FIRST"),
                "PROCESSING   " + rec("A", "09", "SECOND"));
    }

    @Test
    @DisplayName("BR-COBTUPDT-002 action codes A, U, D and * route to add, update, delete and skip")
    void br002_routing() throws Exception {
        Result r = run(rec("*", "", "NOTE"), rec("A", "08", "X"), rec("U", "08", "Y"), rec("D", "08", ""));
        assertThat(r.log()).containsSubsequence("IGNORING COMMENTED LINE", "ADDING RECORD",
                "UPDATING RECORD", "DELETING RECORD");
        assertThat(r.rc()).isZero();
    }

    @Test
    @DisplayName("BR-COBTUPDT-003 unknown action logs the error, RC 4, and continues")
    void br003_invalidType() throws Exception {
        Result r = run(rec("X", "08", ""), rec("A", "08", "AFTER"));
        assertThat(r.log()).contains(Cobol.pic("ERROR: TYPE NOT VALID", 80));
        assertThat(description("08")).isEqualTo(Cobol.pic("AFTER", 50));
        assertThat(r.rc()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-004 add stores the description padded to 50 characters")
    void br004_insertPadded() throws Exception {
        run(rec("A", "08", "CASH BACK"));
        assertThat(description("08")).isEqualTo(Cobol.pic("CASH BACK", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-005 update replaces the description")
    void br005_update() throws Exception {
        Result r = run(rec("U", "01", "PURCHASE RETAIL"));
        assertThat(r.log()).contains("RECORD UPDATED SUCCESSFULLY");
        assertThat(description("01")).isEqualTo(Cobol.pic("PURCHASE RETAIL", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-006 delete removes the type")
    void br006_delete() throws Exception {
        Result r = run(rec("A", "08", "TEMP"), rec("D", "08", ""));
        assertThat(r.log()).contains("RECORD DELETED SUCCESSFULLY");
        assertThat(description("08")).isNull();
    }

    @Test
    @DisplayName("BR-COBTUPDT-007 update or delete of a missing code: 'No records found.' and RC 4")
    void br007_notFound() throws Exception {
        Result r = run(rec("U", "99", "NONE"), rec("D", "98", ""));
        assertThat(r.log().stream().filter(l -> l.startsWith("No records found.")).count()).isEqualTo(2);
        assertThat(r.rc()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-008 duplicate add logs SQLCODE -803 and processing continues")
    void br008_sqlError() throws Exception {
        Result r = run(rec("A", "01", "DUP"), rec("A", "08", "NEXT"));
        assertThat(r.log()).contains(Cobol.pic("Error accessing: TRANSACTION_TYPE table. SQLCODE: -803", 80));
        assertThat(description("08")).isEqualTo(Cobol.pic("NEXT", 50));
        assertThat(r.rc()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-008 delete of a type with categories logs SQLCODE -532")
    void br008_parentKey() throws Exception {
        Result r = run(rec("D", "02", ""));
        assertThat(r.log()).contains(Cobol.pic("Error accessing: TRANSACTION_TYPE table. SQLCODE: -532", 80));
    }

    @Test
    @DisplayName("BR-COBTUPDT-009 a shorter message keeps the tail of an earlier longer one")
    void br009_messageTail() throws Exception {
        Result r = run(rec("A", "01", "DUP"), rec("U", "99", "NONE"));
        String expected = Cobol.stringInto(
                Cobol.pic("Error accessing: TRANSACTION_TYPE table. SQLCODE: -803", 80), "No records found.");
        assertThat(r.log()).contains(expected);
    }

    @Test
    @DisplayName("BR-COBTUPDT-010 return code is 0 when all records succeed and stays 4 after any failure")
    void br010_returnCode() throws Exception {
        assertThat(run(rec("A", "08", "OK")).rc()).isZero();
        setUp();
        assertThat(run(rec("X", "08", ""), rec("A", "09", "OK")).rc()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-011 a failed record does not undo the successful ones")
    void br011_statementAtomicity() throws Exception {
        run(rec("A", "08", "KEEP"), rec("A", "01", "DUP"), rec("A", "09", "KEEP TOO"));
        assertThat(description("08")).isNotNull();
        assertThat(description("09")).isNotNull();
    }

    @Test
    @DisplayName("BR-COBTUPDT-012 a missing input file logs OPEN FILE NOT OK")
    void br012_openFailure() throws Exception {
        StringWriter sw = new StringWriter();
        int rc = new CobtupdtService(ds).run(dir.resolve("missing.dat"), new PrintWriter(sw));
        assertThat(sw.toString()).isEqualTo("OPEN FILE NOT OK\n");
        assertThat(rc).isZero();
    }

    @Test
    @DisplayName("BR-COBTUPDT-013 a successful add writes no warning and keeps RC 0")
    void br013_noWarningHandling() throws Exception {
        Result r = run(rec("A", "08", "OK"));
        assertThat(r.log()).containsExactly("OPEN FILE OK", "PROCESSING   " + rec("A", "08", "OK"),
                "ADDING RECORD", "RECORD INSERTED SUCCESSFULLY");
        assertThat(r.rc()).isZero();
    }
}
