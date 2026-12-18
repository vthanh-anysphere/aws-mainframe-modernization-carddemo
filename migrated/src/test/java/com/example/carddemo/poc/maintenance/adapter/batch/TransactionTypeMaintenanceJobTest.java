package com.example.carddemo.poc.maintenance.adapter.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.platform.cobol.RecordFiles;
import com.example.carddemo.poc.maintenance.application.MaintainTransactionTypes;
import com.example.carddemo.poc.maintenance.application.MaintenanceRun;
import com.example.carddemo.poc.maintenance.application.TransactionTypeTable;
import com.example.carddemo.poc.maintenance.domain.MaintenanceRequest;
import com.example.carddemo.poc.maintenance.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Edge cases replayed from the phase 5 golden captures of the legacy COBTUPDT (golden/poc-cobtupdt-*): the job log
 * and return code must be byte-identical, and the table after the run must hold the same rows. The table is an
 * in-memory stand-in with Db2's results for the statements these cases run (success, or +100 for no row).
 */
class TransactionTypeMaintenanceJobTest {

    private static final Path GOLDEN = Path.of("..", "golden");
    private static final Pattern SEED_ROW = Pattern.compile("^\\s*\\('(..)', '([^']*)'\\)[,;]$");

    static Stream<Arguments> goldenCases() {
        return Stream.of(
                Arguments.of("poc-cobtupdt-add", "BR-COBTUPDT-001 BR-COBTUPDT-002 BR-COBTUPDT-004: add short, full-width and 1-character descriptions, untrimmed"),
                Arguments.of("poc-cobtupdt-update", "BR-COBTUPDT-005: update replaces all 50 characters"),
                Arguments.of("poc-cobtupdt-delete", "BR-COBTUPDT-006: delete ignores the description"),
                Arguments.of("poc-cobtupdt-comment-invalid", "BR-COBTUPDT-003 BR-COBTUPDT-008: comment, 'X', lower-case and blank action; ends RC 4"),
                Arguments.of("poc-cobtupdt-error-then-sql", "BR-COBTUPDT-012: an error followed by a successful insert ends RC 0"),
                Arguments.of("poc-cobtupdt-unvalidated-code", "BR-COBTUPDT-009: letters and blanks are accepted as type codes"),
                Arguments.of("poc-cobtupdt-empty", "BR-COBTUPDT-010: an empty input logs only the open"),
                Arguments.of("poc-cobtupdt-mixed", "BR-COBTUPDT-001..006: a realistic maintenance run"));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("goldenCases")
    @DisplayName("COBTUPDT golden cases replay byte for byte")
    void replaysTheGoldenCase(String caseName, String covers) throws IOException {
        Path dir = GOLDEN.resolve(caseName);
        InMemoryTable table = InMemoryTable.seededFrom(dir.resolve("inputs/seed.sql"));
        List<MaintenanceRequest> requests = RecordFiles.readFixed(dir.resolve("inputs/INPFILE.dat"), MaintenanceFileFormat.INPUT_REC)
                .stream().map(MaintenanceFileFormat::toRequest).toList();

        MaintenanceRun run = new MaintainTransactionTypes(table).run(requests);

        assertThat(String.join("\n", run.log()) + "\n").isEqualTo(Files.readString(dir.resolve("SYSTSPRT.txt"), StandardCharsets.US_ASCII));
        assertThat(run.returnCode().value() + "\n").isEqualTo(Files.readString(dir.resolve("RETURN-CODE.txt"), StandardCharsets.US_ASCII));
        assertThat(table.dump()).isEqualTo(Files.readAllLines(dir.resolve("TRANSACTION_TYPE.dat"), StandardCharsets.US_ASCII));
        assertThat(covers).startsWith("BR-COBTUPDT-");
    }

    /** Keyed in byte order, the order the harness dumps the table in. */
    private static final class InMemoryTable implements TransactionTypeTable {

        private final Map<String, String> rows = new TreeMap<>();

        static InMemoryTable seededFrom(Path seedSql) throws IOException {
            InMemoryTable t = new InMemoryTable();
            boolean inTypes = false;
            for (String line : Files.readAllLines(seedSql, StandardCharsets.UTF_8)) {
                if (line.startsWith("INSERT INTO")) {
                    inTypes = line.contains(".transaction_type (");
                    continue;
                }
                Matcher m = SEED_ROW.matcher(line);
                if (inTypes && m.matches()) {
                    t.rows.put(m.group(1), m.group(2));
                }
            }
            return t;
        }

        @Override
        public SqlOutcome executeInsert(TransactionType row) {
            if (rows.containsKey(row.code())) {
                throw new IllegalStateException("duplicate keys are not part of a measured case");
            }
            rows.put(row.code(), row.description());
            return SqlOutcome.success();
        }

        @Override
        public SqlOutcome executeUpdate(TransactionType row) {
            return rows.replace(row.code(), row.description()) == null ? SqlOutcome.notFound() : SqlOutcome.success();
        }

        @Override
        public SqlOutcome executeDelete(String typeCode) {
            return rows.remove(typeCode) == null ? SqlOutcome.notFound() : SqlOutcome.success();
        }

        List<String> dump() {
            List<String> out = new ArrayList<>();
            rows.forEach((code, description) -> out.add(code + String.format("%02d", description.length())
                    + description + " ".repeat(50 - description.length())));
            return out;
        }
    }
}
