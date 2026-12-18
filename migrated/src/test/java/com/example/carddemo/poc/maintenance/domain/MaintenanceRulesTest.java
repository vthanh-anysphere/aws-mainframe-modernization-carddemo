package com.example.carddemo.poc.maintenance.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MaintenanceRulesTest {

    @Test
    @DisplayName("BR-COBTUPDT-001 a request is X(1) X(2) X(50) and echoes all 53 characters")
    void requestLayout() {
        MaintenanceRequest r = new MaintenanceRequest("A", "08", "LATE FEE" + " ".repeat(42));
        assertThat(r.asRecord()).hasSize(53).startsWith("A08LATE FEE");
        assertThatThrownBy(() -> new MaintenanceRequest("A", "8", " ".repeat(50))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("BR-COBTUPDT-002 BR-COBTUPDT-003 only A, U, D and * are actions; matching is case- and blank-sensitive")
    void actionRouting() {
        assertThat(Action.of("A")).isEqualTo(Action.ADD);
        assertThat(Action.of("U")).isEqualTo(Action.UPDATE);
        assertThat(Action.of("D")).isEqualTo(Action.DELETE);
        assertThat(Action.of("*")).isEqualTo(Action.COMMENT);
        assertThat(Action.of("a")).isEqualTo(Action.INVALID);
        assertThat(Action.of(" ")).isEqualTo(Action.INVALID);
        assertThat(Action.of("X")).isEqualTo(Action.INVALID);
        assertThat(Action.COMMENT.logLine()).isEqualTo("IGNORING COMMENTED LINE");
    }

    @Test
    @DisplayName("BR-COBTUPDT-007 the SQLCODE is edited through PIC ----9 after the fixed text")
    void databaseErrorMessage() {
        // -532 is the Db2 code the export tests for a restricted delete (COTRTUPC.cbl:1638).
        assertThat(MessageArea.initial().databaseError(-532).text().stripTrailing())
                .isEqualTo("Error accessing: TRANSACTION_TYPE table. SQLCODE: -532");
    }

    @Test
    @DisplayName("BR-COBTUPDT-008 a shorter message keeps the tail of a longer earlier one")
    void messageRemnant() {
        MessageArea afterError = MessageArea.initial().databaseError(-532);
        MessageArea afterNotFound = afterError.noRecordsFound();
        assertThat(afterNotFound.text()).hasSize(80)
                .startsWith("No records found.TRANSACTION_TYPE table. SQLCODE: -532");
        assertThat(afterError.invalidAction().text()).startsWith("ERROR: TYPE NOT VALIDSACTION_TYPE table. SQLCODE: -532");
        assertThat(MessageArea.initial().invalidAction().text()).isEqualTo("ERROR: TYPE NOT VALID" + " ".repeat(59));
    }

    @Test
    @DisplayName("BR-COBTUPDT-003 BR-COBTUPDT-012 an error sets 4; any later SQL statement resets it to 0")
    void returnCode() {
        ReturnCode afterError = ReturnCode.initial().afterError();
        assertThat(afterError.value()).isEqualTo(4);
        assertThat(afterError.afterSqlStatement().value()).isZero();
        assertThat(afterError.afterSqlStatement().afterError().value()).isEqualTo(4);
    }
}
