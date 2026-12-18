package com.example.carddemo.poc.maintenance.adapter.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JdbcTransactionTypeTableTest {

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final Savepoint savepoint = mock(Savepoint.class);

    private JdbcTransactionTypeTable open() throws SQLException {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenReturn(connection);
        when(connection.setSavepoint()).thenReturn(savepoint);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        return JdbcTransactionTypeTable.open(ds);
    }

    @Test
    @DisplayName("BR-COBTUPDT-011 one unit of work: a failed statement is rolled back alone, the run commits at normal end")
    void unitOfWork() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(statement.executeUpdate()).thenThrow(new SQLException("blocked", "23503"));
            assertThat(table.executeDelete("05").sqlcode()).isEqualTo(JdbcTransactionTypeTable.DELETE_RESTRICTED);
            verify(connection).rollback(savepoint);
            verify(connection).setAutoCommit(false);
            table.commit();
        }
        verify(connection).commit();
        verify(connection, never()).rollback();
    }

    @Test
    @DisplayName("BR-COBTUPDT-011 a run that does not end normally commits nothing")
    void abnormalEndRollsBack() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(statement.executeUpdate()).thenReturn(1);
            assertThat(table.executeInsert(new TransactionType("08", "LATE FEE")).isSuccess()).isTrue();
        }
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test
    @DisplayName("an update or delete of no row is SQLCODE +100; an unmapped SQLSTATE stops the run")
    void notFoundAndUnmapped() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(statement.executeUpdate()).thenReturn(0);
            assertThat(table.executeUpdate(new TransactionType("99", "X")).isNotFound()).isTrue();
            when(statement.executeUpdate()).thenThrow(new SQLException("duplicate", "23505"));
            assertThatThrownBy(() -> table.executeInsert(new TransactionType("01", "X"))).isInstanceOf(UnmappedSqlStateException.class);
        }
    }
}
