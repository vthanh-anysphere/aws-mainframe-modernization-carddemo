package com.example.carddemo.poc.typelist.application;

import static com.example.carddemo.poc.typelist.application.Terminal.pad;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import com.example.carddemo.poc.typelist.adapter.memory.InMemoryTransactionTypeList;
import com.example.carddemo.poc.typelist.domain.AttentionKey;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.List;
import java.util.Map;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Db2 failures other than the SQLCODEs the export names. The codes are generated: the program treats every value
 * outside its tested ones alike, and no particular Db2 code is assumed. WS-DISP-SQLCODE PIC ----9 shows a 1-4 digit
 * negative code right-aligned in five positions with its minus sign, which is what %5d prints for that range.
 */
class Db2FailureTest {

    private static String sqlcode(int code) {
        return String.format("%5d", code);
    }

    private static boolean untested(int code) {
        return code != SqlOutcome.DELETE_RESTRICTED && code != SqlOutcome.DEADLOCK;
    }

    private static InMemoryTransactionTypeList table(List<TransactionType> rows) {
        return spy(new InMemoryTransactionTypeList(rows, Terminal.CODES_WITH_CATEGORIES));
    }

    @Property(tries = 25)
    void br_cotrtlic_007_priming_failure_sends_the_long_text_and_ends(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        doReturn(SqlOutcome.of(code)).when(table).primingQuery();
        TypeListReply reply = new Terminal(table).fromAdminMenu();
        assertThat(reply).isInstanceOf(TypeListReply.SendText.class);
        String text = ((TypeListReply.SendText) reply).text();
        assertThat(text).hasSize(800).isEqualTo(pad("Db2 access failure. SQLCODE:" + sqlcode(code) + " ", 800));
    }

    @Property(tries = 25)
    void br_cotrtlic_037_forward_open_failure_reads_nothing(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        SqlOutcome failed = SqlOutcome.of(code);
        doReturn(new CursorPage(failed, List.of(), failed, failed)).when(table).readForward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHENTER);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-FORWARD Open SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.codes()).containsOnly(Terminal.low(2));
    }

    @Property(tries = 25)
    void br_cotrtlic_037_page_row_failure_says_close_and_keeps_rows(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        CursorPage partial = new CursorPage(SqlOutcome.success(), Terminal.SEEDED.subList(0, 3), SqlOutcome.of(code), SqlOutcome.success());
        doReturn(partial).when(table).readForward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHENTER);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-FORWARD close SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.codes()).startsWith("01", "02", "03");
    }

    @Property(tries = 25)
    void br_cotrtlic_037_look_ahead_failure_says_fetch(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        CursorPage seven = new CursorPage(SqlOutcome.success(), Terminal.SEEDED, SqlOutcome.of(code), SqlOutcome.success());
        doReturn(seven).when(table).readForward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHENTER);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-FORWARD fetch SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.codes()).hasSize(7).doesNotContain(Terminal.low(2));
        assertThat(t.state().nextPage()).isEqualTo(Indicator.YES);
    }

    @Property(tries = 25)
    void br_cotrtlic_037_close_failures_after_a_full_read(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.withSynthetic(16));
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHPF8);
        List<TransactionType> earlier = Terminal.withSynthetic(14).subList(7, 14).reversed();
        doReturn(new CursorPage(SqlOutcome.success(), earlier, SqlOutcome.success(), SqlOutcome.of(code)))
                .when(table).readBackward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHPF7);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-BACKWARD close SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.codes()).containsExactly("08", "09", "10", "11", "12", "13", "14");
        CursorPage forward = new CursorPage(SqlOutcome.success(), Terminal.SEEDED, SqlOutcome.notFound(), SqlOutcome.of(code));
        doReturn(forward).when(table).readForward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHENTER);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-FORWARD close SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.codes()).containsExactly("01", "02", "03", "04", "05", "06", "07");
    }

    @Property(tries = 25)
    void br_cotrtlic_037_backward_open_failure_is_reported(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.withSynthetic(16));
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHPF8);
        SqlOutcome failed = SqlOutcome.of(code);
        doReturn(new CursorPage(failed, List.of(), failed, failed)).when(table).readBackward(anyString(), any(), anyInt());
        t.press(AttentionKey.DFHPF7);
        assertThat(t.error()).isEqualTo(pad("C-TR-TYPE-BACKWARD Open SQLCODE:" + sqlcode(code) + " ", 78));
    }

    @Property(tries = 25)
    void br_cotrtlic_013_a_failed_count_rejects_the_filters(@ForAll @IntRange(min = -9999, max = -1) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        doReturn(new RowCount(SqlOutcome.of(code), 0)).when(table).countMatching(any());
        t.press(AttentionKey.DFHENTER, "01", null);
        // 9100 sets its Db2 message, then 1290 finds WS-RECORDS-COUNT still 0 and overwrites it
        assertThat(t.error()).isEqualTo(pad("No Records found for these filter conditions", 78));
    }

    @Property(tries = 25)
    void br_cotrtlic_028_other_delete_failures(@ForAll @IntRange(min = -9999, max = -1) int code) {
        Assume.that(untested(code));
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.select(AttentionKey.DFHENTER, Map.of(1, "D"));
        doReturn(SqlOutcome.of(code)).when(table).executeDelete(anyString());
        t.press(AttentionKey.DFHPF10);
        assertThat(t.error()).isEqualTo(pad("Delete failed with message: SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.state().deleteFlag()).isEqualTo(Indicator.YES);
    }

    @Property(tries = 25)
    void br_cotrtlic_033_other_negative_update_codes(@ForAll @IntRange(min = -9999, max = -1) int code) {
        Assume.that(untested(code));
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, null, Map.of(1, "U"), Map.of(1, "PURCHASES"));
        doReturn(SqlOutcome.of(code)).when(table).executeUpdate(any());
        t.press(AttentionKey.DFHPF10);
        assertThat(t.error()).isEqualTo(pad("Update failed with SQLCODE:" + sqlcode(code) + " ", 78));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
    }

    @Property(tries = 25)
    void br_cotrtlic_033_positive_update_warnings_change_nothing(@ForAll @IntRange(min = 1, max = 99) int code) {
        InMemoryTransactionTypeList table = table(Terminal.SEEDED);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, null, Map.of(1, "U"), Map.of(1, "PURCHASES"));
        doReturn(SqlOutcome.of(code)).when(table).executeUpdate(any());
        t.press(AttentionKey.DFHPF10);
        assertThat(t.error()).isEqualTo(pad("", 78));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
    }
}
