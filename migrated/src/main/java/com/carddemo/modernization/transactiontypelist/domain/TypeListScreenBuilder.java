package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.shared.domain.ScreenDateTime;
import com.carddemo.modernization.shared.domain.ScreenText;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 2000-SEND-MAP: 2100-SCREEN-INIT, 2200-SETUP-ARRAY-ATTRIBS, 2300-SCREEN-ARRAY-INIT, 2400-SETUP-SCREEN-ATTRS,
 * 2500-SETUP-MESSAGE (COTRTLIC.cbl:1274-1583). Besides the map it returns the task with the program-area changes
 * these paragraphs make: the pending delete/update flags (2300) and the last-page indicator (2500).
 */
public final class TypeListScreenBuilder {

    /** INFOMSG LENGTH=45 / WS-INFO-MSG PIC X(45). */
    static final int INFO_LENGTH = 45;
    /** ERRMSG LENGTH=78 (COTRTLI.bms:308-311). */
    static final int ERRMSG_LENGTH = 78;
    /** PAGENO LENGTH=3 (COTRTLI.bms:82). */
    static final int PAGENO_LENGTH = 3;

    /** The map and the task after the paragraphs that run while building it. */
    public record Sent(TypeListScreen screen, TypeListTask task) {
    }

    private TypeListScreenBuilder() {
    }

    /** 2100-SCREEN-INIT (lines 1293-1323): CTLI, COTRTLIC, the title lines, MM/DD/YY, HH:MM:SS and the page number. */
    @BusinessRule("BR-COTRTLIC-023")
    public static Sent build(TypeListTask task, LocalDateTime now) {
        ScreenDateTime dateTime = ScreenDateTime.of(now);
        String pageno = TypeListText.pad(Integer.toString(task.programArea().screenNum()), PAGENO_LENGTH);

        List<TypeListScreen.Row> rows = new ArrayList<>();
        for (int i = 1; i <= TypeListCommarea.PAGE_SIZE; i++) {
            rows.add(rowAttributes(task, i));
        }
        TypeListTask afterRows = task;
        for (int i = 1; i <= TypeListCommarea.PAGE_SIZE; i++) {
            RowValues values = rowValues(afterRows, i, rows.get(i - 1));
            rows.set(i - 1, values.row());
            afterRows = values.task();
        }
        TypeListMapField[] filters = filterFields(afterRows);
        Message message = message(afterRows);
        TypeListScreen screen = new TypeListScreen(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, ScreenText.TITLE01,
                ScreenText.TITLE02, dateTime.mmDdYy(), dateTime.hhMmSs(), pageno, filters[0], filters[1], rows, message.infomsg(),
                TypeListText.pad(message.task().messages().returnMsg(), ERRMSG_LENGTH));
        return new Sent(screen, message.task());
    }

    /** 2200-SETUP-ARRAY-ATTRIBS for row I (lines 1329-1374). */
    @BusinessRule({"BR-COTRTLIC-005", "BR-COTRTLIC-008", "BR-COTRTLIC-010", "BR-COTRTLIC-012", "BR-COTRTLIC-015", "BR-COTRTLIC-028"})
    static TypeListScreen.Row rowAttributes(TypeListTask task, int i) {
        TypeListSelection s = task.edits().selection();
        TypeListMapField sel = TypeListMapField.untouched(1);
        TypeListMapField typ = TypeListMapField.untouched(TypeListRow.CODE_LENGTH);
        TypeListMapField desc = TypeListMapField.untouched(TypeListRow.DESCRIPTION_LENGTH).withAttribute(TypeListAttribute.PROTECTED_MDT);
        if (task.programArea().row(i).isLowValues() || task.edits().protectRows()) {
            sel = sel.withAttribute(TypeListAttribute.PROTECTED);
        } else {
            if (s.rowInError(i)) {
                sel = sel.withColor(TypeListColor.RED).withCursor();
            }
            if (s.soleAction(i, TypeListInputEdits.DELETE_CODE)) {
                typ = typ.withColor(TypeListColor.NEUTRAL);
                desc = desc.withColor(TypeListColor.NEUTRAL);
                sel = sel.withCursor();
            }
            if (s.soleAction(i, TypeListInputEdits.UPDATE_CODE)) {
                typ = typ.withColor(TypeListColor.NEUTRAL);
                if (task.updateCompleted()) {
                    sel = sel.withCursor();
                    desc = desc.withColor(TypeListColor.NEUTRAL);
                } else {
                    desc = desc.withCursor().withAttribute(TypeListAttribute.UNPROTECTED_MDT);
                    if (s.rowDescription() != TypeListDescriptionCheck.VALID) {
                        desc = desc.withColor(TypeListColor.RED);
                    }
                }
            }
            sel = sel.withAttribute(TypeListAttribute.UNPROTECTED_MDT);
        }
        return new TypeListScreen.Row(sel, typ, desc);
    }

    private record RowValues(TypeListScreen.Row row, TypeListTask task) {
    }

    /**
     * 2300-SCREEN-ARRAY-INIT for row I (lines 1383-1430): the rows come from the COMMAREA copy, the sole D/U row
     * sets its pending flag (or loses its code once the action is done), an update row shows the edited text.
     */
    @BusinessRule({"BR-COTRTLIC-011", "BR-COTRTLIC-012", "BR-COTRTLIC-013", "BR-COTRTLIC-015", "BR-COTRTLIC-016", "BR-COTRTLIC-018",
        "BR-COTRTLIC-022"})
    private static RowValues rowValues(TypeListTask task, int i, TypeListScreen.Row attributes) {
        TypeListCommarea area = task.programArea();
        TypeListRow shown = area.row(i);
        if (shown.isLowValues()) {
            return new RowValues(attributes, task);
        }
        TypeListSelection s = task.edits().selection();
        if (s.soleAction(i, TypeListInputEdits.DELETE_CODE)) {
            if (task.deleted()) {
                s = s.withBlankSelect(i);
            } else {
                area = area.withDeleteFlag(TypeListFlag.YES);
            }
        }
        String description;
        if (s.soleAction(i, TypeListInputEdits.UPDATE_CODE)) {
            if (task.updateCompleted()) {
                s = s.withBlankSelect(i);
            } else {
                area = area.withUpdateFlag(TypeListFlag.YES);
            }
            if (s.dataChanged() == TypeListDataChange.CHANGES) {
                description = s.rowDescription() == TypeListDescriptionCheck.BLANK
                        ? TypeListText.pad(TypeListLiterals.ASTERISK, TypeListRow.DESCRIPTION_LENGTH)
                        : s.rowIn(i).description();
            } else {
                description = shown.description();
            }
        } else {
            description = shown.description();
        }
        TypeListScreen.Row row = new TypeListScreen.Row(attributes.trtsel().withValue(String.valueOf(s.select(i))),
                attributes.trttyp().withValue(shown.code()), attributes.trtypd().withValue(description));
        return new RowValues(row, task.withProgramArea(area).withEdits(task.edits().withSelection(s)));
    }

    /** 2400-SETUP-SCREEN-ATTRS (lines 1438-1498): filter values, protection and the cursor when there is no error. */
    @BusinessRule({"BR-COTRTLIC-005", "BR-COTRTLIC-008", "BR-COTRTLIC-012", "BR-COTRTLIC-028"})
    static TypeListMapField[] filterFields(TypeListTask task) {
        TypeListFilters f = task.edits().filters();
        int actions = task.edits().selection().actionsRequested();
        TypeListMapField type = TypeListMapField.untouched(2);
        TypeListMapField desc = TypeListMapField.untouched(TypeListRow.DESCRIPTION_LENGTH);
        CardDemoCommarea ca = task.commarea();
        boolean firstDisplay = !task.commareaReceived()
                || ca.pgmContext() == CardDemoCommarea.PGM_ENTER && TypeListLiterals.ADMIN_PROGRAM.equals(ca.fromProgram());
        if (!firstDisplay) {
            if (actions > 0) {
                type = type.withValue(f.inTypeCd()).withAttribute(TypeListAttribute.AUTOSKIP_MDT).withColor(TypeListColor.BLUE);
            } else if (f.typeFlag() == TypeListFilterState.VALID || f.typeFlag() == TypeListFilterState.NOT_OK) {
                type = type.withValue(f.inTypeCd()).withAttribute(TypeListAttribute.UNPROTECTED_MDT);
            } else if ("0 ".equals(f.inTypeCd())) {
                type = type.withValue(TypeListText.lowValues(2));
            } else {
                type = type.withValue(TypeListText.lowValues(2)).withAttribute(TypeListAttribute.UNPROTECTED_MDT);
            }
            if (actions > 0) {
                desc = desc.withValue(f.inTypeDesc()).withAttribute(TypeListAttribute.AUTOSKIP_MDT).withColor(TypeListColor.BLUE);
            } else if (f.descFlag() == TypeListFilterState.VALID || f.descFlag() == TypeListFilterState.NOT_OK) {
                desc = desc.withValue(f.inTypeDesc()).withAttribute(TypeListAttribute.UNPROTECTED_MDT);
            } else {
                desc = desc.withAttribute(TypeListAttribute.UNPROTECTED_MDT);
            }
        }
        if (f.typeFlag() == TypeListFilterState.NOT_OK) {
            type = type.withColor(TypeListColor.RED).withCursor();
        }
        if (f.descFlag() == TypeListFilterState.NOT_OK) {
            desc = desc.withColor(TypeListColor.RED).withCursor();
        }
        boolean paging = task.aid() == TypeListAid.PFK07 || task.aid() == TypeListAid.PFK08;
        if (!task.edits().inputError() && !(actions > 0 && !paging)) {
            type = type.withCursor();
        }
        return new TypeListMapField[] {type, desc};
    }

    private record Message(TypeListMapField infomsg, TypeListTask task) {
    }

    /** 2500-SETUP-MESSAGE (lines 1504-1583): the information line and the paging messages. */
    @BusinessRule({"BR-COTRTLIC-012", "BR-COTRTLIC-013", "BR-COTRTLIC-015", "BR-COTRTLIC-016", "BR-COTRTLIC-019", "BR-COTRTLIC-020",
        "BR-COTRTLIC-022", "BR-COTRTLIC-024", "BR-COTRTLIC-034"})
    private static Message message(TypeListTask task) {
        TypeListSelection s = task.edits().selection();
        TypeListFilters f = task.edits().filters();
        TypeListCommarea area = task.programArea();
        TypeListMessageArea msgs = task.messages();
        TypeListAid aid = task.aid();
        // 2100 SET WS-NO-INFO-MESSAGE (line 1320) has emptied WS-INFO-MSG, so every WS-NO-INFO-MESSAGE test in
        // this EVALUATE is true: the prompts depend only on the filters, and WHEN OTHER (line 1553) is never reached.
        String info = "";
        boolean nextPageNone = area.nextPageInd() == TypeListFlag.LOW_VALUES;
        if (task.deleted()) {
            info = TypeListLiterals.INFORM_DELETE_SUCCESS;
        } else if (task.updateCompleted()) {
            info = TypeListLiterals.INFORM_UPDATE_SUCCESS;
        } else if (f.anyNotOk()) {
            info = "";
        } else if (aid == TypeListAid.ENTER && s.deletesRequested() > 0 && s.onlyOneAction() && s.onlyOneValidAction()) {
            if (f.noneChanged()) {
                info = TypeListLiterals.INFORM_DELETE;
            }
        } else if (aid == TypeListAid.ENTER && s.updatesRequested() > 0 && s.onlyOneAction() && s.onlyOneValidAction()) {
            if (f.noneChanged()) {
                info = TypeListLiterals.INFORM_UPDATE;
            }
        } else if (aid == TypeListAid.PFK07 && area.isFirstPage()) {
            msgs = msgs.move(TypeListLiterals.NO_PREVIOUS_PAGES);
        } else if (aid == TypeListAid.PFK08 && nextPageNone && area.lastPageDisplayed() == TypeListCommarea.LAST_PAGE_SHOWN) {
            msgs = msgs.move(TypeListLiterals.NO_MORE_PAGES);
        } else if (aid == TypeListAid.PFK08 && nextPageNone) {
            info = TypeListLiterals.INFORM_REC_ACTIONS;
            if (area.lastPageDisplayed() == TypeListCommarea.LAST_PAGE_NOT_SHOWN) {
                area = area.withLastPageDisplayed(TypeListCommarea.LAST_PAGE_SHOWN);
            }
        } else {
            info = TypeListLiterals.INFORM_REC_ACTIONS;
        }
        TypeListMapField field = new TypeListMapField(" ".repeat(INFO_LENGTH), TypeListAttribute.MAP_DEFAULT, TypeListColor.DARK_ATTRIBUTE, false);
        if (!info.isEmpty() && !msgs.is(TypeListLiterals.NO_RECORDS_FOUND)) {
            field = new TypeListMapField(centred(info), TypeListAttribute.MAP_DEFAULT, TypeListColor.NEUTRAL, false);
        }
        return new Message(field, task.withProgramArea(area).withMessages(msgs));
    }

    /**
     * Lines 1562-1571: WS-STRING-MID = (45 - length) / 2 + 1 stored in PIC 9(3), so a half is truncated, then the
     * text goes into the space-filled WS-STRING-OUT at that position.
     */
    @BusinessRule("BR-COTRTLIC-024")
    static String centred(String info) {
        String padded = TypeListText.pad(info, INFO_LENGTH);
        int len = TypeListText.trim(padded).length();
        int mid = (INFO_LENGTH - len) / 2 + 1;
        return TypeListText.pad(" ".repeat(mid - 1) + padded.substring(0, len), INFO_LENGTH);
    }
}
