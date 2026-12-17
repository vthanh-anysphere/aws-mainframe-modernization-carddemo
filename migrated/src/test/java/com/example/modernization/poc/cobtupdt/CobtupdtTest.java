package com.example.modernization.poc.cobtupdt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.shared.cobol.Pic;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CobtupdtTest {

    private final InMemoryTransactionTypeMaintenance table = new InMemoryTransactionTypeMaintenance();
    private final Cobtupdt program = new Cobtupdt(table);

    private static String rec(String line) {
        return Pic.x(line, 53);
    }

    private static String msg80(String text) {
        return Pic.x(text, 80);
    }

    @Test
    @DisplayName("BR-COBTUPDT-001 BR-COBTUPDT-014 each line is processed in file order with the exact log lines")
    void processesLinesInFileOrder() {
        table.withType("02", "Payment");
        Cobtupdt.RunResult r = program.run(List.of(
                "*COMMENT LINE",
                "A08Refund",
                "U02Payment by card",
                "D08"));

        assertThat(r.displayLines()).containsExactly(
                "OPEN FILE OK",
                "PROCESSING   " + rec("*COMMENT LINE"),
                "IGNORING COMMENTED LINE",
                "PROCESSING   " + rec("A08Refund"),
                "ADDING RECORD",
                "RECORD INSERTED SUCCESSFULLY",
                "PROCESSING   " + rec("U02Payment by card"),
                "UPDATING RECORD",
                "RECORD UPDATED SUCCESSFULLY",
                "PROCESSING   " + rec("D08"),
                "DELETING RECORD",
                "RECORD DELETED SUCCESSFULLY");
        assertThat(r.displayLines().get(1)).hasSize(66);
        assertThat(r.returnCode()).isZero();
        assertThat(table.rows).containsOnlyKeys("02");
    }

    @Test
    @DisplayName("BR-COBTUPDT-003 add inserts the 2-char code and the 50-char blank-padded description")
    void addInsertsPaddedDescription() {
        Cobtupdt.RunResult r = program.run(List.of("A15Fee"));

        assertThat(r.displayLines()).endsWith("ADDING RECORD", "RECORD INSERTED SUCCESSFULLY");
        assertThat(table.rows).containsEntry("15", Pic.x("Fee", 50));
        assertThat(r.returnCode()).isZero();
    }

    @Test
    @DisplayName("BR-COBTUPDT-003 BR-COBTUPDT-007 duplicate code on add logs SQLCODE -803 in an 80-char line, RC 4")
    void addDuplicateIsDatabaseError() {
        table.withType("01", "Purchase");
        Cobtupdt.RunResult r = program.run(List.of("A01Purchase again"));

        assertThat(r.displayLines()).endsWith("ADDING RECORD",
                msg80("Error accessing: TRANSACTION_TYPE table. SQLCODE: -803"));
        assertThat(r.displayLines().get(r.displayLines().size() - 1)).hasSize(80);
        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(table.rows).containsEntry("01", Pic.x("Purchase", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-004 update replaces only the description of the matching code")
    void updateReplacesDescription() {
        table.withType("03", "Credit").withType("04", "Authorization");
        Cobtupdt.RunResult r = program.run(List.of("U03Credit memo"));

        assertThat(r.displayLines()).endsWith("UPDATING RECORD", "RECORD UPDATED SUCCESSFULLY");
        assertThat(table.rows).containsEntry("03", Pic.x("Credit memo", 50))
                .containsEntry("04", Pic.x("Authorization", 50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-005 delete removes the type and ignores the description")
    void deleteRemovesType() {
        table.withType("05", "Refund");
        Cobtupdt.RunResult r = program.run(List.of("D05anything here"));

        assertThat(r.displayLines()).endsWith("DELETING RECORD", "RECORD DELETED SUCCESSFULLY");
        assertThat(table.rows).isEmpty();
    }

    @Test
    @DisplayName("BR-COBTUPDT-005 BR-COBTUPDT-007 delete of a type with categories is refused with SQLCODE -532")
    void deleteRestrictedByCategory() {
        table.withType("01", "Purchase").withCategory("01");
        Cobtupdt.RunResult r = program.run(List.of("D01"));

        assertThat(r.displayLines()).endsWith("DELETING RECORD",
                msg80("Error accessing: TRANSACTION_TYPE table. SQLCODE: -532"));
        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(table.rows).containsKey("01");
    }

    @Test
    @DisplayName("BR-COBTUPDT-006 update or delete of an unknown code logs 'No records found.', RC 4, and continues")
    void notFoundIsReportedAndProcessingContinues() {
        Cobtupdt.RunResult r = program.run(List.of("U99Nothing", "D98", "A97Added"));

        assertThat(r.displayLines()).containsExactly(
                "OPEN FILE OK",
                "PROCESSING   " + rec("U99Nothing"),
                "UPDATING RECORD",
                msg80("No records found."),
                "PROCESSING   " + rec("D98"),
                "DELETING RECORD",
                msg80("No records found."),
                "PROCESSING   " + rec("A97Added"),
                "ADDING RECORD",
                "RECORD INSERTED SUCCESSFULLY");
        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(table.rows).containsOnlyKeys("97");
    }

    @Test
    @DisplayName("BR-COBTUPDT-002 any action other than A U D * (blank, lower case) is rejected")
    void invalidActionRejected() {
        Cobtupdt.RunResult r = program.run(List.of("a10lower", "", "X11"));

        assertThat(r.displayLines()).containsExactly(
                "OPEN FILE OK",
                "PROCESSING   " + rec("a10lower"),
                msg80("ERROR: TYPE NOT VALID"),
                "PROCESSING   " + rec(""),
                msg80("ERROR: TYPE NOT VALID"),
                "PROCESSING   " + rec("X11"),
                msg80("ERROR: TYPE NOT VALID"));
        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(table.rows).isEmpty();
    }

    @Test
    @DisplayName("BR-COBTUPDT-007 SQLCODE is edited as PIC ----9")
    void sqlcodeEditing() {
        assertThat(Cobtupdt.editSqlcode(-803)).isEqualTo(" -803");
        assertThat(Cobtupdt.editSqlcode(-532)).isEqualTo(" -532");
        assertThat(Cobtupdt.editSqlcode(-9)).isEqualTo("   -9");
        assertThat(Cobtupdt.editSqlcode(0)).isEqualTo("    0");
        assertThat(Cobtupdt.editSqlcode(-911)).isEqualTo(" -911");
        assertThat(Cobtupdt.editSqlcode(-9999)).isEqualTo("-9999");
        assertThat(Cobtupdt.editSqlcode(-10803)).isEqualTo(" -803");
    }

    @Test
    @DisplayName("BR-COBTUPDT-008 errors never stop the run and RC stays 4 after later successes")
    void errorsDoNotStopRun() {
        table.withType("01", "Purchase");
        Cobtupdt.RunResult r = program.run(List.of("A01Dup", "A02Payment", "*done"));

        assertThat(r.displayLines()).endsWith("RECORD INSERTED SUCCESSFULLY",
                "PROCESSING   " + rec("*done"), "IGNORING COMMENTED LINE");
        assertThat(r.returnCode()).isEqualTo(4);
        assertThat(table.rows).containsKeys("01", "02");
    }

    @Test
    @DisplayName("BR-COBTUPDT-009 non-numeric and blank codes and blank descriptions go to the table unchanged")
    void noValidation() {
        Cobtupdt.RunResult r = program.run(List.of("AXY", "A  "));

        assertThat(r.returnCode()).isZero();
        assertThat(table.rows).containsEntry("XY", " ".repeat(50)).containsEntry("  ", " ".repeat(50));
    }

    @Test
    @DisplayName("BR-COBTUPDT-010 positive SQLCODE warnings other than +100 are silent")
    void positiveWarningsSilent() {
        table.withType("01", "Purchase").forceNext(12).forceNext(12).forceNext(12);
        Cobtupdt.RunResult r = program.run(List.of("A02x", "U01y", "D01"));

        assertThat(r.displayLines()).containsExactly(
                "OPEN FILE OK",
                "PROCESSING   " + rec("A02x"), "ADDING RECORD",
                "PROCESSING   " + rec("U01y"), "UPDATING RECORD",
                "PROCESSING   " + rec("D01"), "DELETING RECORD");
        assertThat(r.returnCode()).isZero();
    }

    @Test
    @DisplayName("BR-COBTUPDT-011 a shorter error message keeps the tail of the previous one")
    void returnMessageResidue() {
        table.withType("01", "Purchase");
        Cobtupdt.RunResult r = program.run(List.of("A01Dup", "U55x", "?"));

        List<String> l = r.displayLines();
        assertThat(l.get(3)).isEqualTo(msg80("Error accessing: TRANSACTION_TYPE table. SQLCODE: -803"));
        assertThat(l.get(6)).isEqualTo(msg80("No records found.TRANSACTION_TYPE table. SQLCODE: -803"));
        assertThat(l.get(8)).isEqualTo(msg80("ERROR: TYPE NOT VALIDSACTION_TYPE table. SQLCODE: -803"));
    }

    @Test
    @DisplayName("BR-COBTUPDT-013 short lines are blank-padded and CR is dropped like a fixed 53-byte record")
    void fixedRecordNormalisation() {
        Cobtupdt.RunResult r = program.run(List.of("A20Short\r", "A21" + "D".repeat(60)));

        assertThat(r.displayLines().get(1)).isEqualTo("PROCESSING   " + rec("A20Short"));
        assertThat(r.displayLines().get(4)).isEqualTo("PROCESSING   A21" + "D".repeat(50));
        assertThat(table.rows).containsEntry("20", Pic.x("Short", 50)).containsEntry("21", "D".repeat(50));
    }
}
