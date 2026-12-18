package com.carddemo.modernization.transactiontypelist.adapter.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JdbcTypeListStoreTest {

    @Test
    @DisplayName("BR-COTRTLIC-032 every statement names carddemo.transaction_type")
    void tableName() {
        for (String sql : new String[] {JdbcTypeListStore.COUNT_SQL, JdbcTypeListStore.FORWARD_SQL, JdbcTypeListStore.BACKWARD_SQL,
            JdbcTypeListStore.UPDATE_SQL, JdbcTypeListStore.DELETE_SQL}) {
            assertThat(sql).contains("carddemo.transaction_type");
        }
    }

    @Test
    @DisplayName("BR-COTRTLIC-007 BR-COTRTLIC-019 BR-COTRTLIC-020 cursors: >= key ascending forward, < key descending backward, byte order")
    void cursorOrder() {
        assertThat(JdbcTypeListStore.FORWARD_SQL).contains("tr_type COLLATE \"C\" >= ").endsWith("ORDER BY tr_type COLLATE \"C\"");
        assertThat(JdbcTypeListStore.BACKWARD_SQL).contains("tr_type COLLATE \"C\" < ").endsWith("ORDER BY tr_type COLLATE \"C\" DESC");
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 BR-COTRTLIC-006 filter predicates apply only when their flag is '1'; LIKE has no escape character")
    void filterPredicates() {
        assertThat(JdbcTypeListStore.COUNT_SQL).contains("= '1' AND tr_type = ").contains("<> '1'")
                .contains("tr_description LIKE TRIM(CAST(? AS VARCHAR(52))) ESCAPE ''");
    }

    @Test
    @DisplayName("BR-COTRTLIC-014 SQLSTATE 23503 is SQLCODE -532; other SQLSTATEs, deadlock included, have no SQLCODE (OQ-6-1)")
    void sqlstateMapping() {
        TypeListSqlStatus restricted = JdbcTypeListStore.namedStatus(new SQLException("still referenced", "23503")).orElseThrow();
        assertThat(restricted.sqlcode()).isEqualTo(-532);
        assertThat(restricted.text()).isEqualTo("still referenced");
        assertThat(JdbcTypeListStore.namedStatus(new SQLException("deadlock", "40P01"))).isEmpty();
        assertThat(JdbcTypeListStore.namedStatus(new SQLException("no state"))).isEmpty();
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 a database that cannot be reached is a failure, not an invented SQLCODE")
    void unreachableDatabase() {
        TypeListDbSettings settings = new TypeListDbSettings("jdbc:postgresql://127.0.0.1:1/none", "nobody", "unused");
        assertThatThrownBy(() -> JdbcTypeListStore.open(settings)).isInstanceOf(TypeListDatabaseException.class);
        assertThat(settings.toString()).doesNotContain("unused");
    }
}
