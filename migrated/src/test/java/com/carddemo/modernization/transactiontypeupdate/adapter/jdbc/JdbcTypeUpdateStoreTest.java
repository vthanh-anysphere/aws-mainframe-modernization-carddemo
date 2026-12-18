package com.carddemo.modernization.transactiontypeupdate.adapter.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateStoreFailure;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import java.sql.SQLException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JdbcTypeUpdateStoreTest {

    @Test
    @DisplayName("BR-COTRTUPC-032 BR-COTRTUPC-044: a foreign key violation (23503) is SQLCODE -532 with the first line of the message")
    void foreignKeyViolationIsMinus532() {
        TypeUpdateSqlResult r = JdbcTypeUpdateStore.outcomeOf(new SQLException(
                "ERROR: update or delete on table \"transaction_type\" violates foreign key constraint\n  Detail: Key is still referenced",
                "23503"));
        assertThat(r.isUnmapped()).isFalse();
        assertThat(r.code()).isEqualTo(-532);
        assertThat(r.errorText()).isEqualTo("ERROR: update or delete on table \"transaction_type\" violates foreign key constraint");
    }

    @Test
    @DisplayName("BR-COTRTUPC-044: SQLSTATEs COTRTUPC names no SQLCODE for stay unmapped (23505 not tested by the program; -911 is OQ-6-1)")
    void otherSqlstatesStayUnmapped() {
        for (String state : new String[] {"23505", "40P01", "55P03", "57014", "08006"}) {
            TypeUpdateSqlResult r = JdbcTypeUpdateStore.outcomeOf(new SQLException("ERROR: failed", state));
            assertThat(r.isUnmapped()).as(state).isTrue();
            assertThat(r.unmappedSqlstate()).isEqualTo(state);
            assertThat(JdbcTypeUpdateStore.db2Sqlcode(state)).isEmpty();
        }
        assertThat(JdbcTypeUpdateStore.outcomeOf(new SQLException("no state")).unmappedSqlstate()).isEqualTo(JdbcTypeUpdateStore.NO_SQLSTATE);
    }

    @Test
    @DisplayName("BR-COTRTUPC-035: a connection that cannot be opened is a store failure, which abends the task")
    void connectionFailureIsStoreFailure() {
        TypeUpdateDbSettings settings = new TypeUpdateDbSettings("jdbc:none:carddemo", "carddemo", "not-a-secret");
        assertThatThrownBy(() -> JdbcTypeUpdateStore.open(settings)).isInstanceOf(TypeUpdateStoreFailure.class);
        assertThat(settings.toString()).doesNotContain("not-a-secret");
    }
}
