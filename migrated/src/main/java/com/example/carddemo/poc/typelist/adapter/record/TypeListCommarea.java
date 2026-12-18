package com.example.carddemo.poc.typelist.adapter.record;

import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.ListRow;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * WS-COMMAREA PIC X(2000) as COMMON-RETURN builds it (COTRTLIC.cbl:899-915): CARDDEMO-COMMAREA in bytes 1-160,
 * WS-THIS-PROGCOMMAREA (COTRTLIC.cbl:377-418) in bytes 161-587, spaces after.
 */
public final class TypeListCommarea {

    public static final int LENGTH = 2000;
    public static final int SESSION_LENGTH = 160;
    public static final int STATE_LENGTH = 427;

    public static final RecordLayout PROGRAM_AREA = programArea();

    private TypeListCommarea() {
    }

    private static RecordLayout programArea() {
        RecordLayout.Builder b = RecordLayout.builder("WS-THIS-PROGCOMMAREA", STATE_LENGTH, StandardCharsets.US_ASCII,
                        ZonedDecimal.Convention.ASCII_OVERPUNCH)
                .alphanumeric("WS-CA-TYPE-CD", 0, 2)
                .alphanumeric("WS-CA-TYPE-DESC", 2, 50);
        for (int i = 1; i <= ListState.MAX_SCREEN_LINES; i++) {
            int offset = 52 + (i - 1) * 52;
            b = b.alphanumeric(codeField(i), offset, 2).alphanumeric(descField(i), offset + 2, 50);
        }
        return b.binary("WS-CA-ROW-SELECTED", 416, "S9(4)")
                .alphanumeric("WS-CA-LAST-TR-CODE", 418, 2)
                .alphanumeric("WS-CA-FIRST-TR-CODE", 420, 2)
                .display("WS-CA-SCREEN-NUM", 422, "9(1)")
                .display("WS-CA-LAST-PAGE-DISPLAYED", 423, "9(1)")
                .alphanumeric("WS-CA-NEXT-PAGE-IND", 424, 1)
                .alphanumeric("WS-CA-DELETE-FLAG", 425, 1)
                .alphanumeric("WS-CA-UPDATE-FLAG", 426, 1)
                .build();
    }

    static String codeField(int row) {
        return "WS-CA-ROW-TR-CODE-OUT(" + row + ")";
    }

    static String descField(int row) {
        return "WS-CA-ROW-TR-DESC-OUT(" + row + ")";
    }

    /** DFHCOMMAREA(1:160); a shorter COMMAREA is padded with spaces (assumption in MIGRATION_NOTES.md). */
    public static SessionArea session(byte[] commarea) {
        return new SessionArea(CopybookLayouts.CARDDEMO_COMMAREA.read(padded(commarea, SESSION_LENGTH)));
    }

    /** DFHCOMMAREA(161:427); a COMMAREA without the whole list state restores an initialized one (assumption). */
    public static ListState state(byte[] commarea) {
        if (commarea.length < SESSION_LENGTH + STATE_LENGTH) {
            return ListState.initialized();
        }
        FixedRecord r = PROGRAM_AREA.read(Arrays.copyOfRange(commarea, SESSION_LENGTH, SESSION_LENGTH + STATE_LENGTH));
        List<ListRow> rows = new ArrayList<>();
        for (int i = 1; i <= ListState.MAX_SCREEN_LINES; i++) {
            rows.add(new ListRow(r.text(codeField(i)), r.text(descField(i))));
        }
        return new ListState(r.text("WS-CA-TYPE-CD"), r.text("WS-CA-TYPE-DESC"), rows,
                r.number("WS-CA-ROW-SELECTED").intValueExact(), r.text("WS-CA-LAST-TR-CODE"), r.text("WS-CA-FIRST-TR-CODE"),
                r.number("WS-CA-SCREEN-NUM").intValueExact(), r.number("WS-CA-LAST-PAGE-DISPLAYED").intValueExact(),
                indicator(r, "WS-CA-NEXT-PAGE-IND"), indicator(r, "WS-CA-DELETE-FLAG"), indicator(r, "WS-CA-UPDATE-FLAG"));
    }

    /** The 2000 bytes passed on RETURN TRANSID(CTLI). */
    public static byte[] encode(SessionArea session, ListState state) {
        FixedRecord r = PROGRAM_AREA.blank()
                .withText("WS-CA-TYPE-CD", state.typeFilter())
                .withText("WS-CA-TYPE-DESC", state.descFilter());
        for (int i = 1; i <= ListState.MAX_SCREEN_LINES; i++) {
            r = r.withText(codeField(i), state.row(i).code()).withText(descField(i), state.row(i).description());
        }
        r = r.withNumber("WS-CA-ROW-SELECTED", BigDecimal.valueOf(state.rowSelected()))
                .withText("WS-CA-LAST-TR-CODE", state.lastTrCode())
                .withText("WS-CA-FIRST-TR-CODE", state.firstTrCode())
                .withNumber("WS-CA-SCREEN-NUM", BigDecimal.valueOf(state.screenNum()))
                .withNumber("WS-CA-LAST-PAGE-DISPLAYED", BigDecimal.valueOf(state.lastPageDisplayed()))
                .withText("WS-CA-NEXT-PAGE-IND", String.valueOf(state.nextPage().code()))
                .withText("WS-CA-DELETE-FLAG", String.valueOf(state.deleteFlag().code()))
                .withText("WS-CA-UPDATE-FLAG", String.valueOf(state.updateFlag().code()));
        byte[] out = new byte[LENGTH];
        Arrays.fill(out, (byte) ' ');
        System.arraycopy(session.area().toBytes(), 0, out, 0, SESSION_LENGTH);
        System.arraycopy(r.toBytes(), 0, out, SESSION_LENGTH, STATE_LENGTH);
        return out;
    }

    private static Indicator indicator(FixedRecord r, String field) {
        return Indicator.of(r.text(field).charAt(0));
    }

    private static byte[] padded(byte[] bytes, int length) {
        byte[] out = new byte[length];
        Arrays.fill(out, (byte) ' ');
        System.arraycopy(bytes, 0, out, 0, Math.min(bytes.length, length));
        return out;
    }
}
