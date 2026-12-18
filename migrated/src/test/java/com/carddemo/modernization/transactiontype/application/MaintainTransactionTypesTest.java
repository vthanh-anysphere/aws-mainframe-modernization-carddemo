package com.carddemo.modernization.transactiontype.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.transactiontype.domain.MaintenanceRecord;
import com.carddemo.modernization.transactiontype.domain.SqlOutcome;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Expected lines are the legacy SYSTSPRT of the golden cases named on each test (golden/&lt;case&gt;/SYSTSPRT.txt). */
class MaintainTransactionTypesTest {

    private static final String PAD80 = " ".repeat(80);

    private final MaintainTransactionTypes useCase = new MaintainTransactionTypes();

    private static MaintenanceRecord rec(String action, String code, String desc) {
        return new MaintenanceRecord(action, code, String.format("%-50s", desc));
    }

    private static String padded(String message) {
        return message + PAD80.substring(message.length());
    }

    /** Seed rows of ctl/DB2LTTYP.ctl; the SQLCODEs a Db2 store returns come from {@link Scripted}. */
    private static final class InMemoryStore implements TransactionTypeStore {
        private final TreeMap<String, String> rows = new TreeMap<>();

        InMemoryStore() {
            rows.put("01", "PURCHASE");
            rows.put("07", "ADJUSTMENT");
        }

        @Override
        public SqlOutcome saveNew(String typeCode, String description) {
            rows.put(typeCode, description);
            return SqlOutcome.SUCCESS;
        }

        @Override
        public SqlOutcome saveDescription(String typeCode, String description) {
            return rows.replace(typeCode, description) == null ? SqlOutcome.NOT_FOUND : SqlOutcome.SUCCESS;
        }

        @Override
        public SqlOutcome removeType(String typeCode) {
            return rows.remove(typeCode) == null ? SqlOutcome.NOT_FOUND : SqlOutcome.SUCCESS;
        }
    }

    /** Returns the given SQLCODEs in order, whatever the statement. */
    private record Scripted(List<SqlOutcome> outcomes, List<String> calls) implements TransactionTypeStore {
        Scripted(SqlOutcome... outcomes) {
            this(new ArrayList<>(List.of(outcomes)), new ArrayList<>());
        }

        private SqlOutcome next(String call) {
            calls.add(call);
            return outcomes.remove(0);
        }

        @Override
        public SqlOutcome saveNew(String typeCode, String description) {
            return next("insert " + typeCode);
        }

        @Override
        public SqlOutcome saveDescription(String typeCode, String description) {
            return next("update " + typeCode);
        }

        @Override
        public SqlOutcome removeType(String typeCode) {
            return next("delete " + typeCode);
        }
    }

    @Test
    @DisplayName("BR-COBTUPDT-007, BR-COBTUPDT-015")
    void add_echoes_the_record_and_reports_the_insert_BR_COBTUPDT_007_015() {
        // golden/poc-cobtupdt-add, first record
        InMemoryStore store = new InMemoryStore();
        MaintenanceRun run = useCase.run(List.of(rec("A", "08", "BALANCE TRANSFER")), store);

        assertThat(run.systsprt()).containsExactly("OPEN FILE OK",
                "PROCESSING   A08BALANCE TRANSFER                                  ",
                "ADDING RECORD", "RECORD INSERTED SUCCESSFULLY");
        assertThat(run.returnCode()).isZero();
        assertThat(store.rows.get("08")).hasSize(50);
    }

    @Test
    @DisplayName("BR-COBTUPDT-004, BR-COBTUPDT-012, BR-COBTUPDT-013")
    void invalid_action_sets_return_code_4_and_keeps_going_BR_COBTUPDT_004_012_013() {
        // golden/poc-cobtupdt-invalid-action-last
        InMemoryStore store = new InMemoryStore();
        MaintenanceRun run = useCase.run(List.of(rec("A", "12", "CHARGEBACK"), rec("*", "  ", "NEXT RECORD HAS A BAD ACTION"),
                rec("X", "01", "NOT AN ACTION")), store);

        assertThat(run.systsprt()).endsWith("PROCESSING   X01NOT AN ACTION                                     ",
                padded("ERROR: TYPE NOT VALID"));
        assertThat(run.returnCode()).isEqualTo(4);
        assertThat(store.rows).containsKey("12");
    }

    @Test
    @DisplayName("BR-COBTUPDT-002, BR-COBTUPDT-004")
    void lower_case_and_blank_actions_are_not_actions_BR_COBTUPDT_002_004() {
        // golden/poc-cobtupdt-lowercase-action and poc-cobtupdt-blank-action
        MaintenanceRun lower = useCase.run(List.of(rec("a", "13", "LOWER CASE ADD")), new InMemoryStore());
        MaintenanceRun blank = useCase.run(List.of(rec(" ", "01", "BLANK ACTION")), new InMemoryStore());

        assertThat(lower.systsprt()).last().isEqualTo(padded("ERROR: TYPE NOT VALID"));
        assertThat(blank.returnCode()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-003")
    void comments_touch_nothing_BR_COBTUPDT_003() {
        // golden/poc-cobtupdt-comments
        Scripted store = new Scripted();
        MaintenanceRun run = useCase.run(List.of(rec("*", "01", "WOULD BE IGNORED")), store);

        assertThat(run.systsprt()).last().isEqualTo("IGNORING COMMENTED LINE");
        assertThat(store.calls()).isEmpty();
    }

    @Test
    @DisplayName("BR-COBTUPDT-018")
    void empty_input_reports_only_the_open_BR_COBTUPDT_018() {
        // golden/poc-cobtupdt-empty-input
        assertThat(useCase.run(List.of(), new Scripted()).systsprt()).containsExactly("OPEN FILE OK");
    }

    @Test
    @DisplayName("BR-COBTUPDT-005, BR-COBTUPDT-006")
    void fields_are_used_as_read_BR_COBTUPDT_005_006() {
        // golden/poc-cobtupdt-unvalidated-fields
        InMemoryStore store = new InMemoryStore();
        useCase.run(List.of(rec("A", "1 ", "ONE CHARACTER CODE"), rec("A", "ZZ", ""), rec("U", "01", "payment")), store);

        assertThat(store.rows.get("1 ")).isEqualTo(String.format("%-50s", "ONE CHARACTER CODE"));
        assertThat(store.rows.get("ZZ")).isBlank().hasSize(50);
        assertThat(store.rows.get("01")).startsWith("payment ");
    }

    @Test
    @DisplayName("BR-COBTUPDT-008, BR-COBTUPDT-009")
    void update_and_delete_not_found_report_no_records_BR_COBTUPDT_008_009() {
        // SQLCODE +100 handling, COBTUPDT.cbl:180-184 and 210-214 (not measured in parity: OQ-5 probes)
        MaintenanceRun run = useCase.run(List.of(rec("U", "55", "NO SUCH TYPE"), rec("D", "55", "")),
                new Scripted(SqlOutcome.NOT_FOUND, SqlOutcome.NOT_FOUND));

        assertThat(run.systsprt()).containsSubsequence("UPDATING RECORD", padded("No records found."),
                "DELETING RECORD", padded("No records found."));
        assertThat(run.returnCode()).isEqualTo(4);
    }

    @Test
    @DisplayName("BR-COBTUPDT-010, BR-COBTUPDT-011")
    void errors_show_the_edited_sqlcode_and_leave_earlier_text_BR_COBTUPDT_010_011() {
        // -803: the duplicate-key SQLCODE named in app-authorization-ims-db2-mq/cbl/COPAUS2C.cbl:203
        MaintenanceRun run = useCase.run(List.of(rec("A", "01", "DUPLICATE"), rec("U", "55", "NO SUCH TYPE")),
                new Scripted(new SqlOutcome(-803), SqlOutcome.NOT_FOUND));

        String error = "Error accessing: TRANSACTION_TYPE table. SQLCODE: -803";
        assertThat(run.systsprt()).contains(padded(error));
        assertThat(run.systsprt()).last().isEqualTo("No records found." + error.substring(17) + PAD80.substring(error.length()));
    }

    @Test
    @DisplayName("BR-COBTUPDT-012")
    void a_later_success_does_not_reset_the_return_code_BR_COBTUPDT_012() {
        MaintenanceRun run = useCase.run(List.of(rec("X", "01", "BAD"), rec("A", "17", "AFTER BAD")), new InMemoryStore());

        assertThat(run.returnCode()).isEqualTo(4);
    }
}
