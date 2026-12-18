package com.example.carddemo.poc.typeupdate.adapter.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JdbcTransactionTypeTableTest {

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet resultSet = mock(ResultSet.class);
    private final Savepoint savepoint = mock(Savepoint.class);

    private JdbcTransactionTypeTable open() throws SQLException {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenReturn(connection);
        when(connection.setSavepoint()).thenReturn(savepoint);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        return JdbcTransactionTypeTable.open(ds);
    }

    @Test
    @DisplayName("BR-COTRTUPC-015 BR-COTRTUPC-017 SELECT by code: the row, or SQLCODE +100")
    void select() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(resultSet.next()).thenReturn(true, false);
            // DB2LTTYP.ctl:17
            when(resultSet.getString(1)).thenReturn("01");
            when(resultSet.getString(2)).thenReturn("PURCHASE");
            assertThat(table.executeSelect("01")).isEqualTo(SelectResult.found(new TransactionType("01", "PURCHASE")));
            assertThat(table.executeSelect("99")).isEqualTo(SelectResult.notFound());
            verify(statement).setString(1, "99");
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-027 BR-COTRTUPC-029 UPDATE of no row is +100; SYNCPOINT commits")
    void updateAndSyncpoint() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(statement.executeUpdate()).thenReturn(0, 1);
            assertThat(table.executeUpdate(new TransactionType("08", "LATE FEE")).isNotFound()).isTrue();
            assertThat(table.executeInsert(new TransactionType("08", "LATE FEE")).isSuccess()).isTrue();
            table.syncpoint();
            verify(connection).setAutoCommit(false);
            verify(connection).commit();
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-037 a delete blocked by the category foreign key is -532 and is rolled back alone")
    void deleteRestricted() throws SQLException {
        try (JdbcTransactionTypeTable table = open()) {
            when(statement.executeUpdate()).thenThrow(new SQLException("blocked", "23503"));
            assertThat(table.executeDelete("01")).isEqualTo(SqlResult.of(SqlResult.DELETE_RESTRICTED, ""));
            verify(connection).rollback(savepoint);
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-031 BR-COTRTUPC-038 errors with no SQLCODE in the export are not translated; task end backs out")
    void unmappedAndTaskEnd() throws SQLException {
        JdbcTransactionTypeTable table = open();
        when(statement.executeUpdate()).thenThrow(new SQLException("deadlock", "40P01"));
        assertThatThrownBy(() -> table.executeUpdate(new TransactionType("01", "X"))).isInstanceOf(UnmappedSqlStateException.class);
        table.close();
        verify(connection).rollback();
        verify(connection).close();
    }
}
