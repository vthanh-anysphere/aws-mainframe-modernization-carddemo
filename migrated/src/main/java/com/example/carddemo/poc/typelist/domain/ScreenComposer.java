package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolDates;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 2000-SEND-MAP (COTRTLIC.cbl:1274-1596): header, row attributes, row values, filter attributes and messages, in
 * that order. Besides the map it returns the list state, because 2300 arms the pending delete or update and 2500
 * records that the last page was shown.
 */
public final class ScreenComposer {

    /** CCDA-TITLE01 / CCDA-TITLE02 (app/cpy/COTTL01Y.cpy). */
    public static final String TITLE01 = "      AWS Mainframe Modernization       ";
    public static final String TITLE02 = "              CardDemo                  ";
    public static final String THIS_TRANID = "CTLI";
    public static final String THIS_PROGRAM = "COTRTLIC";
    public static final String ADMIN_PROGRAM = "COADM01C";

    /** WS-CURDATE-MM-DD-YY and WS-CURTIME-HH-MM-SS (app/cpy/CSDAT01Y.cpy). */
    static final RecordLayout DATE_MM_DD_YY = RecordLayout.builder("WS-CURDATE-MM-DD-YY", 8, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("WS-CURDATE-MM", 0, "9(2)").alphanumeric("FILLER-1", 2, 1)
            .display("WS-CURDATE-DD", 3, "9(2)").alphanumeric("FILLER-2", 5, 1)
            .display("WS-CURDATE-YY", 6, "9(2)").build();
    static final RecordLayout TIME_HH_MM_SS = RecordLayout.builder("WS-CURTIME-HH-MM-SS", 8, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("WS-CURTIME-HH", 0, "9(2)").alphanumeric("FILLER-1", 2, 1)
            .display("WS-CURTIME-MM", 3, "9(2)").alphanumeric("FILLER-2", 5, 1)
            .display("WS-CURTIME-SS", 6, "9(2)").build();

    public record Composed(ListScreenOutput screen, ListState state) {
    }

    private ScreenComposer() {
    }

    public static Composed compose(Conversation c, LocalDateTime now) {
        ListState state = c.state();
        List<ScreenRowOutput> rows = new ArrayList<>();
        for (int i = 1; i <= ListState.MAX_SCREEN_LINES; i++) {
            ScreenRowOutput attributes = rowAttributes(c, i);
            RowValues values = rowValues(c, state, i);
            state = values.state();
            rows.add(new ScreenRowOutput(attributes.select().withValue(values.select()), attributes.code().withValue(values.code()),
                    attributes.description().withValue(values.description())));
        }
        ScreenField[] filters = filterAttributes(c);
        Messages messages = messages(c, state);
        ListScreenOutput screen = new ListScreenOutput(TITLE01, TITLE02, THIS_TRANID, THIS_PROGRAM, currentDate(now), currentTime(now),
                Alphanumeric.move(Integer.toString(c.state().screenNum()), 3), filters[0], filters[1], rows,
                messages.info(), Alphanumeric.move(messages.error().text(), 78));
        return new Composed(screen, messages.state());
    }

    /** 2100-SCREEN-INIT date: mm/dd/yy from FUNCTION CURRENT-DATE, the year cut to its last two digits. */
    @BusinessRule("BR-COTRTLIC-040")
    static String currentDate(LocalDateTime now) {
        int ccyymmdd = CobolDates.toCcyymmdd(now.toLocalDate());
        return new String(DATE_MM_DD_YY.blank()
                .withNumber("WS-CURDATE-MM", BigDecimal.valueOf(ccyymmdd / 100 % 100)).withText("FILLER-1", "/")
                .withNumber("WS-CURDATE-DD", BigDecimal.valueOf(ccyymmdd % 100)).withText("FILLER-2", "/")
                .withNumber("WS-CURDATE-YY", BigDecimal.valueOf(ccyymmdd / 10000 % 100)).toBytes(), StandardCharsets.US_ASCII);
    }

    @BusinessRule("BR-COTRTLIC-040")
    static String currentTime(LocalDateTime now) {
        return new String(TIME_HH_MM_SS.blank()
                .withNumber("WS-CURTIME-HH", BigDecimal.valueOf(now.getHour())).withText("FILLER-1", ":")
                .withNumber("WS-CURTIME-MM", BigDecimal.valueOf(now.getMinute())).withText("FILLER-2", ":")
                .withNumber("WS-CURTIME-SS", BigDecimal.valueOf(now.getSecond())).toBytes(), StandardCharsets.US_ASCII);
    }

    /** 2200-SETUP-ARRAY-ATTRIBS for row i. */
    @BusinessRule({"BR-COTRTLIC-042", "BR-COTRTLIC-022", "BR-COTRTLIC-023", "BR-COTRTLIC-027", "BR-COTRTLIC-030", "BR-COTRTLIC-038"})
    static ScreenRowOutput rowAttributes(Conversation c, int i) {
        EditResult e = c.edits();
        ScreenField select = lowField(1);
        ScreenField code = lowField(2);
        ScreenField desc = lowField(50).withAttribute(FieldAttribute.DFHBMPRF);
        if (c.state().row(i).isEmpty() || e.protectSelectRows()) {
            select = select.withAttribute(FieldAttribute.DFHBMPRO);
        } else {
            if (e.selectErrors().get(i - 1)) {
                select = select.withColor(FieldColor.DFHRED).withCursor();
            }
            if (e.actionArmed(i, InputEdits.DELETE_FLAG)) {
                code = code.withColor(FieldColor.DFHNEUTR);
                desc = desc.withColor(FieldColor.DFHNEUTR);
                select = select.withCursor();
            }
            if (e.actionArmed(i, InputEdits.UPDATE_FLAG)) {
                code = code.withColor(FieldColor.DFHNEUTR);
                if (c.updateCompleted()) {
                    select = select.withCursor();
                    desc = desc.withColor(FieldColor.DFHNEUTR);
                } else {
                    desc = desc.withCursor().withAttribute(FieldAttribute.DFHBMFSE);
                    if (e.rowDescription() != DescriptionEdit.VALID) {
                        desc = desc.withColor(FieldColor.DFHRED);
                    }
                }
            }
            select = select.withAttribute(FieldAttribute.DFHBMFSE);
        }
        return new ScreenRowOutput(select, code, desc);
    }

    private record RowValues(String select, String code, String description, ListState state) {
    }

    /** 2300-SCREEN-ARRAY-INIT for row i: values, and the pending delete or update it arms. */
    @BusinessRule({"BR-COTRTLIC-027", "BR-COTRTLIC-028", "BR-COTRTLIC-030", "BR-COTRTLIC-033"})
    private static RowValues rowValues(Conversation c, ListState state, int i) {
        ListRow row = state.row(i);
        if (row.isEmpty()) {
            return new RowValues(Alphanumeric.lowValues(1), Alphanumeric.lowValues(2), Alphanumeric.lowValues(50), state);
        }
        EditResult e = c.edits();
        String select = e.selection(i);
        ListState out = state;
        if (e.actionArmed(i, InputEdits.DELETE_FLAG)) {
            if (c.deleted() == Indicator.YES) {
                select = " ";
            } else {
                out = out.withDeleteFlag(Indicator.YES);
            }
        }
        String desc = row.description();
        if (e.actionArmed(i, InputEdits.UPDATE_FLAG)) {
            if (c.updateCompleted()) {
                select = " ";
            } else {
                out = out.withUpdateFlag(Indicator.YES);
            }
            if (e.changesOccurred()) {
                desc = e.rowDescription() == DescriptionEdit.BLANK
                        ? Alphanumeric.move(InputEdits.ASTERISK, ListRow.DESCRIPTION_LENGTH)
                        : e.rowDescsIn().get(i - 1);
            }
        }
        return new RowValues(select, row.code(), desc, out);
    }

    /** 2400-SETUP-SCREEN-ATTRS: the two filter fields and the cursor; index 0 is the type filter, 1 the description. */
    @BusinessRule({"BR-COTRTLIC-041", "BR-COTRTLIC-010", "BR-COTRTLIC-013"})
    static ScreenField[] filterAttributes(Conversation c) {
        EditResult e = c.edits();
        ScreenField type = lowField(2);
        ScreenField desc = lowField(50);
        boolean firstDisplay = c.commareaLength() == 0
                || c.session().isPgmEnter() && c.session().fromProgram().equals(ADMIN_PROGRAM);
        if (!firstDisplay) {
            if (e.actionsRequested() > 0) {
                type = type.withValue(e.inTypeCd()).withAttribute(FieldAttribute.DFHBMASF).withColor(FieldColor.DFHBLUE);
            } else if (e.typeFilter() == FilterEdit.VALID || e.typeFilter() == FilterEdit.NOT_OK) {
                type = type.withValue(e.inTypeCd()).withAttribute(FieldAttribute.DFHBMFSE);
            } else if (!Alphanumeric.equal(e.inTypeCd(), "0")) {
                type = type.withAttribute(FieldAttribute.DFHBMFSE);
            }
            if (e.actionsRequested() > 0) {
                desc = desc.withValue(e.inTypeDesc()).withAttribute(FieldAttribute.DFHBMASF).withColor(FieldColor.DFHBLUE);
            } else if (e.descFilter() == FilterEdit.VALID || e.descFilter() == FilterEdit.NOT_OK) {
                desc = desc.withValue(e.inTypeDesc()).withAttribute(FieldAttribute.DFHBMFSE);
            } else {
                desc = desc.withAttribute(FieldAttribute.DFHBMFSE);
            }
        }
        if (e.typeFilter() == FilterEdit.NOT_OK) {
            type = type.withColor(FieldColor.DFHRED).withCursor();
        }
        if (e.descFilter() == FilterEdit.NOT_OK) {
            desc = desc.withColor(FieldColor.DFHRED).withCursor();
        }
        boolean actionKeepsCursor = e.actionsRequested() > 0 && c.aid() != Aid.PFK07 && c.aid() != Aid.PFK08;
        if (!e.inputError() && !actionKeepsCursor) {
            type = type.withCursor();
        }
        return new ScreenField[] {type, desc};
    }

    private record Messages(ScreenField info, ReturnMessage error, ListState state) {
    }

    /** 2500-SETUP-MESSAGE: the first matching WHEN decides the information line; PF7/PF8 limits set the error line. */
    @BusinessRule({"BR-COTRTLIC-039", "BR-COTRTLIC-019", "BR-COTRTLIC-020", "BR-COTRTLIC-021", "BR-COTRTLIC-024",
            "BR-COTRTLIC-027", "BR-COTRTLIC-028", "BR-COTRTLIC-030", "BR-COTRTLIC-033", "BR-COTRTLIC-035"})
    private static Messages messages(Conversation c, ListState state) {
        EditResult e = c.edits();
        Aid aid = c.aid();
        ReturnMessage error = c.message();
        ListState out = state;
        InfoMessage info = InfoMessage.NONE;
        boolean filtersUnchanged = e.typeFilterChanged() == Indicator.NO && e.descFilterChanged() == Indicator.NO;
        if (c.deleted() == Indicator.YES) {
            info = InfoMessage.DELETE_SUCCESS;
        } else if (c.updateCompleted()) {
            info = InfoMessage.UPDATE_SUCCESS;
        } else if (e.typeFilter() == FilterEdit.NOT_OK || e.descFilter() == FilterEdit.NOT_OK) {
            info = InfoMessage.NONE;
        } else if (aid == Aid.ENTER && e.deletesRequested() > 0 && e.onlyOneAction() && e.onlyOneValidAction()) {
            info = filtersUnchanged ? InfoMessage.DELETE : InfoMessage.NONE;
        } else if (aid == Aid.ENTER && e.updatesRequested() > 0 && e.onlyOneAction() && e.onlyOneValidAction()) {
            info = filtersUnchanged ? InfoMessage.UPDATE : InfoMessage.NONE;
        } else if (aid == Aid.PFK07 && state.isFirstPage()) {
            error = error.overwrite(ReturnMessage.NO_PREVIOUS_PAGES);
        } else if (aid == Aid.PFK08 && state.nextPageNotExists() && state.lastPageShown()) {
            error = error.overwrite(ReturnMessage.NO_MORE_PAGES);
        } else if (aid == Aid.PFK08 && state.nextPageNotExists()) {
            info = InfoMessage.REC_ACTIONS;
            if (state.lastPageNotShown()) {
                out = state.withLastPageDisplayed(ListState.LAST_PAGE_SHOWN);
            }
        } else {
            info = InfoMessage.REC_ACTIONS;
        }
        ScreenField line = new ScreenField(InfoMessage.NONE.text(), FieldAttribute.UNCHANGED, FieldColor.DFHBMDAR, false);
        if (!info.isNone() && !error.is(ReturnMessage.NO_RECORDS_FOUND)) {
            line = new ScreenField(info.centred(), FieldAttribute.UNCHANGED, FieldColor.DFHNEUTR, false);
        }
        return new Messages(line, error, out);
    }

    private static ScreenField lowField(int length) {
        return new ScreenField(Alphanumeric.lowValues(length), FieldAttribute.UNCHANGED, FieldColor.UNCHANGED, false);
    }
}
