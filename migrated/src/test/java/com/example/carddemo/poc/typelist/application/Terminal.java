package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.poc.typelist.adapter.legacy.CicsProgramNavigation;
import com.example.carddemo.poc.typelist.adapter.legacy.CotrtupcGateway;
import com.example.carddemo.poc.typelist.adapter.legacy.DiagnosticSqlMessageFormatter;
import com.example.carddemo.poc.typelist.adapter.record.TypeListCommarea;
import com.example.carddemo.poc.typelist.domain.AttentionKey;
import com.example.carddemo.poc.typelist.domain.ListRow;
import com.example.carddemo.poc.typelist.domain.ListScreenInput;
import com.example.carddemo.poc.typelist.domain.ListScreenOutput;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.ScreenRowInput;
import com.example.carddemo.poc.typelist.domain.ScreenRowOutput;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import com.example.carddemo.shared.domain.TransactionType;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A 3270 session for tests: keeps the COMMAREA between tasks as CICS does (through the 2000-byte codec) and sends
 * back the map fields the way BMS returns them: the FSET row fields always, filters as typed.
 */
final class Terminal {

    /** FUNCTION CURRENT-DATE for every task of a test. */
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 9, 5, 7);

    /** DB2LTTYP.ctl:17-23, the rows loaded into CARDDEMO.TRANSACTION_TYPE. */
    static final List<TransactionType> SEEDED = List.of(
            new TransactionType("01", "PURCHASE"), new TransactionType("02", "PAYMENT"),
            new TransactionType("03", "CREDIT"), new TransactionType("04", "AUTHORIZATION"),
            new TransactionType("05", "REFUND"), new TransactionType("06", "REVERAL"),
            new TransactionType("07", "ADJUSTMENT"));
    /** DB2LTCAT.ctl:20-37: every seeded type has TRANSACTION_TYPE_CATEGORY rows. */
    static final List<String> CODES_WITH_CATEGORIES = List.of("01", "02", "03", "04", "05", "06", "07");

    private final ListTransactionTypes transaction;
    private byte[] commarea = new byte[0];
    private ListScreenOutput screen;
    private TypeListReply last;

    Terminal(TransactionTypeList table) {
        this.transaction = new ListTransactionTypes(table, new DiagnosticSqlMessageFormatter(), new CicsProgramNavigation(),
                new CotrtupcGateway());
    }

    /** Synthetic rows 08.. without categories, for paging and successful deletes (assumption in MIGRATION_NOTES.md). */
    static List<TransactionType> withSynthetic(int lastCode) {
        List<TransactionType> rows = new ArrayList<>(SEEDED);
        for (int i = 8; i <= lastCode; i++) {
            rows.add(new TransactionType(String.format("%02d", i), "SYNTHETIC TYPE " + i));
        }
        return rows;
    }

    /** COADM01C option: XCTL to COTRTLIC with the session it built, context 'first entry'. */
    TypeListReply fromAdminMenu() {
        SessionArea session = new SessionArea(CopybookLayouts.CARDDEMO_COMMAREA.blank()).withFromTranid("CA00")
                .withFromProgram("COADM01C").withUserType("A").withPgmEnter().withLastMap("COADM1A").withLastMapset("COADM01");
        return task(session.area().toBytes(), AttentionKey.DFHENTER, ListScreenInput.lowValues());
    }

    TypeListReply startWithoutCommarea() {
        return task(new byte[0], AttentionKey.DFHENTER, ListScreenInput.lowValues());
    }

    TypeListReply press(AttentionKey key) {
        return press(key, null, null, Map.of(), Map.of());
    }

    TypeListReply press(AttentionKey key, String typeFilter, String descFilter) {
        return press(key, typeFilter, descFilter, Map.of(), Map.of());
    }

    TypeListReply select(AttentionKey key, Map<Integer, String> selects) {
        return press(key, null, null, selects, Map.of());
    }

    /** Filters: null leaves the field as last displayed. Rows: the displayed values unless overridden. */
    TypeListReply press(AttentionKey key, String typeFilter, String descFilter, Map<Integer, String> selects,
                        Map<Integer, String> descriptions) {
        List<ScreenRowInput> rows = new ArrayList<>();
        for (int i = 1; i <= ListState.MAX_SCREEN_LINES; i++) {
            ScreenRowOutput out = screen.rows().get(i - 1);
            String select = selects.getOrDefault(i, out.select().value());
            String desc = descriptions.containsKey(i) ? Alphanumeric.move(descriptions.get(i), 50) : out.description().value();
            rows.add(new ScreenRowInput(select, out.code().value(), desc));
        }
        String type = typeFilter == null ? screen.typeFilter().value() : Alphanumeric.move(typeFilter, 2);
        String desc = descFilter == null ? screen.descFilter().value() : Alphanumeric.move(descFilter, 50);
        return task(commarea, key, new ListScreenInput(type, desc, rows));
    }

    TypeListReply task(byte[] area, AttentionKey key, ListScreenInput input) {
        last = transaction.handle(new TypeListRequest(area.length, TypeListCommarea.session(area), TypeListCommarea.state(area),
                key, input, NOW));
        if (last instanceof TypeListReply.SendMap map) {
            screen = map.screen();
            commarea = TypeListCommarea.encode(map.session(), map.state());
        }
        return last;
    }

    ListScreenOutput screen() {
        return screen;
    }

    ListState state() {
        return TypeListCommarea.state(commarea);
    }

    SessionArea session() {
        return TypeListCommarea.session(commarea);
    }

    byte[] commarea() {
        return commarea.clone();
    }

    String error() {
        return screen.errorMessage();
    }

    String info() {
        return screen.infoMessage().value();
    }

    List<String> codes() {
        List<String> out = new ArrayList<>();
        for (ScreenRowOutput r : screen.rows()) {
            out.add(r.code().value());
        }
        return out;
    }

    static String low(int n) {
        return Alphanumeric.lowValues(n);
    }

    static String pad(String s, int n) {
        return Alphanumeric.move(s, n);
    }

    static ListRow row(String code, String desc) {
        return new ListRow(code, pad(desc, 50));
    }
}
