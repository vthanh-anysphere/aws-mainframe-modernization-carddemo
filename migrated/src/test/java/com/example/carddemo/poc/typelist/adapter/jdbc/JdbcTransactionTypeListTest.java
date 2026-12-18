package com.example.carddemo.poc.typelist.adapter.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JdbcTransactionTypeListTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final ResultSet rows = mock(ResultSet.class);

    private static final CursorFilter NO_FILTER = new CursorFilter(false, "00", false, Alphanumeric.spaces(52));

    private JdbcTransactionTypeList table() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        return new JdbcTransactionTypeList(dataSource);
    }

    @Test
    @DisplayName("BR-COTRTLIC-009 forward cursor: key >= start, legacy filter predicates, explicit byte-order ORDER BY")
    void forwardCursor() throws SQLException {
        JdbcTransactionTypeList table = table();
        // DB2LTTYP.ctl:17-18
        when(rows.next()).thenReturn(true, true, false);
        when(rows.getString(1)).thenReturn("01", "02");
        when(rows.getString(2)).thenReturn("PURCHASE", "PAYMENT");
        CursorPage page = table.readForward("  ", new CursorFilter(true, "01", true, Alphanumeric.move("%PU%", 52)), 8);
        assertThat(page.rows()).containsExactly(new TransactionType("01", "PURCHASE"), new TransactionType("02", "PAYMENT"));
        assertThat(page.end().isNotFound()).isTrue();
        assertThat(page.open().isSuccess()).isTrue();
        verify(connection).prepareStatement(JdbcTransactionTypeList.FORWARD);
        assertThat(JdbcTransactionTypeList.FORWARD).contains("tr_type COLLATE \"C\" >= ?").endsWith("ORDER BY tr_type COLLATE \"C\"");
        verify(statement).setString(1, "  ");
        verify(statement).setString(2, "1");
        verify(statement).setString(3, "01");
        verify(statement).setString(6, Alphanumeric.move("%PU%", 52));
        verify(statement).setString(7, "1");
        verify(statement).setMaxRows(8);
    }

    @Test
    @DisplayName("BR-COTRTLIC-017 backward cursor: key < start in descending order; a full read ends without +100")
    void backwardCursor() throws SQLException {
        JdbcTransactionTypeList table = table();
        when(rows.next()).thenReturn(true);
        when(rows.getString(1)).thenReturn("07");
        when(rows.getString(2)).thenReturn("ADJUSTMENT");
        CursorPage page = table.readBackward("08", NO_FILTER, 1);
        assertThat(page.rows()).hasSize(1);
        assertThat(page.end().isSuccess()).isTrue();
        assertThat(JdbcTransactionTypeList.BACKWARD).contains("tr_type COLLATE \"C\" < ?").endsWith("ORDER BY tr_type COLLATE \"C\" DESC");
        verify(connection).prepareStatement(JdbcTransactionTypeList.BACKWARD);
        verify(statement).setString(2, "");
    }

    @Test
    @DisplayName("BR-COTRTLIC-013 count with the same predicates")
    void count() throws SQLException {
        JdbcTransactionTypeList table = table();
        when(rows.next()).thenReturn(true);
        when(rows.getInt(1)).thenReturn(3);
        assertThat(table.countMatching(NO_FILTER).count()).isEqualTo(3);
        verify(connection).prepareStatement(JdbcTransactionTypeList.COUNT);
    }

    @Test
    @DisplayName("BR-COTRTLIC-028 BR-COTRTLIC-033 BR-COTRTLIC-034 changes: no row is +100, a RESTRICT violation is -532")
    void changes() throws SQLException {
        JdbcTransactionTypeList table = table();
        when(statement.executeUpdate()).thenReturn(1, 0);
        TransactionType padded = new TransactionType("02", Alphanumeric.move("Payment", 50));
        assertThat(table.executeUpdate(padded).isSuccess()).isTrue();
        verify(statement).setString(1, Alphanumeric.move("Payment", 50));
        assertThat(table.executeDelete("99").isNotFound()).isTrue();
        when(statement.executeUpdate()).thenThrow(new SQLException("restricted", "23503"));
        // DB2LTCAT.ctl:20 has categories for 01; COTRTLIC.cbl:1914
        SqlOutcome restricted = table.executeDelete("01");
        assertThat(restricted.sqlcode()).isEqualTo(SqlOutcome.DELETE_RESTRICTED);
        assertThat(restricted.diagnostics()).isEqualTo("restricted");
    }

    @Test
    @DisplayName("BR-COTRTLIC-007 BR-COTRTLIC-037 an SQLSTATE without a known SQLCODE is not given an invented one")
    void unmapped() throws SQLException {
        JdbcTransactionTypeList table = table();
        when(statement.executeQuery()).thenThrow(new SQLException("down", "08006"));
        assertThatThrownBy(table::primingQuery).isInstanceOf(UnmappedSqlStateException.class);
        assertThatThrownBy(() -> table.readForward("  ", NO_FILTER, 8)).isInstanceOf(UnmappedSqlStateException.class);
        when(statement.executeUpdate()).thenThrow(new SQLException("deadlock", "40P01"));
        assertThatThrownBy(() -> table.executeDelete("01")).isInstanceOf(UnmappedSqlStateException.class);
    }

    @Test
    @DisplayName("BR-COTRTLIC-007 priming query")
    void priming() throws SQLException {
        JdbcTransactionTypeList table = table();
        when(rows.next()).thenReturn(true);
        assertThat(table.primingQuery().isSuccess()).isTrue();
        verify(connection).prepareStatement(JdbcTransactionTypeList.PRIMING);
    }
}
