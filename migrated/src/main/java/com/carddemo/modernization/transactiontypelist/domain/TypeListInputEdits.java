package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayList;
import java.util.List;

/**
 * 1000-RECEIVE-MAP: 1100-RECEIVE-SCREEN then 1200-EDIT-INPUTS in the legacy order 1210 (rows), 1230 (description
 * filter), 1220 (type filter), 1290 (cross edits) (COTRTLIC.cbl:919-1271). The 9100 count runs between the filter
 * edits and the cross edit, so the caller runs it and hands the result to {@link #crossEdit}.
 */
public final class TypeListInputEdits {

    /** LIT-DELETE-FLAG. */
    public static final char DELETE_CODE = 'D';
    /** LIT-UPDATE-FLAG. */
    public static final char UPDATE_CODE = 'U';
    /** LIT-ALL-ALPHANUM-FROM-X (lines 65-72). */
    static final String ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ" + "abcdefghijklmnopqrstuvwxyz" + "0123456789";
    /** MOVE 50 TO WS-EDIT-ALPHANUM-LENGTH (line 1085). */
    static final int DESCRIPTION_EDIT_LENGTH = 50;

    /** The edits, the program area they changed (filters, paging, selected row) and the message area. */
    public record Step(TypeListEdits edits, TypeListCommarea programArea, TypeListMessageArea messages) {
    }

    private TypeListInputEdits() {
    }

    /** 1100-RECEIVE-SCREEN and 1200-EDIT-INPUTS up to the cross edits. */
    @BusinessRule({"BR-COTRTLIC-002", "BR-COTRTLIC-009"})
    public static Step receiveAndEdit(TypeListMapInput map, TypeListCommarea programArea, TypeListMessageArea messages) {
        StringBuilder flags = new StringBuilder();
        List<TypeListRow> rowsIn = new ArrayList<>();
        for (int i = 1; i <= TypeListCommarea.PAGE_SIZE; i++) {
            TypeListMapInput.Row row = map.row(i);
            flags.append(row.trtseli());
            rowsIn.add(new TypeListRow(row.trttypi(), receivedDescription(row.trtypdi())));
        }
        TypeListFilters filters = TypeListFilters.initial();
        ArrayStep array = editArray(flags.toString(), rowsIn, filters, programArea, messages);
        TypeListEdits edits = new TypeListEdits(array.inputError(), false, filters, array.selection());
        Step afterDesc = editDescriptionFilter(map.trdesci(), new Step(edits, array.programArea(), array.messages()));
        return editTypeFilter(map.trtypei(), afterDesc);
    }

    /** Lines 944-950: '*' or spaces become LOW-VALUES, anything else is trimmed. */
    static String receivedDescription(String trtypdi) {
        if (trtypdi.equals(TypeListText.pad(TypeListLiterals.ASTERISK, TypeListRow.DESCRIPTION_LENGTH)) || TypeListText.isSpaces(trtypdi)) {
            return TypeListText.lowValues(TypeListRow.DESCRIPTION_LENGTH);
        }
        return TypeListText.pad(TypeListText.trim(trtypdi), TypeListRow.DESCRIPTION_LENGTH);
    }

    private record ArrayStep(TypeListSelection selection, TypeListCommarea programArea, TypeListMessageArea messages, boolean inputError) {
    }

    private record DescriptionStep(TypeListDataChange dataChanged, TypeListDescriptionCheck check, TypeListMessageArea messages,
            boolean inputError) {
    }

    /**
     * 1210-EDIT-ARRAY (lines 982-1057). The filter-changed test at lines 991-994 reads flags that 1220/1230 set only
     * later in the same task, so it always sees a space and never clears the selections (reproduced, BR-COTRTLIC-009).
     */
    @BusinessRule({"BR-COTRTLIC-009", "BR-COTRTLIC-010", "BR-COTRTLIC-029", "BR-COTRTLIC-030"})
    private static ArrayStep editArray(String flags, List<TypeListRow> rowsIn, TypeListFilters filters, TypeListCommarea programArea,
            TypeListMessageArea messages) {
        if (filters.typeChanged() == TypeListFlag.YES || filters.descChanged() == TypeListFlag.YES) {
            TypeListSelection cleared = new TypeListSelection(" ".repeat(TypeListCommarea.PAGE_SIZE), " ".repeat(TypeListCommarea.PAGE_SIZE),
                    rowsIn, 0, 0, 0, 0, 0, TypeListFlag.SPACES, TypeListFlag.SPACES, TypeListDataChange.UNSET, TypeListDescriptionCheck.VALID);
            return new ArrayStep(cleared, programArea, messages, false);
        }
        int noActions = TypeListText.count(flags, ' ') + TypeListText.count(flags, TypeListText.LOW_VALUE);
        int deletes = TypeListText.count(flags, DELETE_CODE);
        int updates = TypeListText.count(flags, UPDATE_CODE);
        int actions = TypeListCommarea.PAGE_SIZE - noActions;
        int valid = deletes + updates;
        boolean moreThanOne = actions >= 2 && actions <= TypeListCommarea.PAGE_SIZE;

        StringBuilder errors = new StringBuilder(" ".repeat(TypeListCommarea.PAGE_SIZE));
        int selected = 0;
        TypeListFlag bad = TypeListFlag.LOW_VALUES;
        boolean inputError = false;
        TypeListMessageArea msgs = messages;
        TypeListDataChange dataChanged = TypeListDataChange.UNSET;
        TypeListDescriptionCheck check = TypeListDescriptionCheck.VALID;
        for (int i = TypeListCommarea.PAGE_SIZE; i >= 1; i--) {
            char code = flags.charAt(i - 1);
            if (code == DELETE_CODE || code == UPDATE_CODE) {
                selected = i;
                if (moreThanOne) {
                    errors.setCharAt(i - 1, '1');
                    bad = TypeListFlag.YES;
                }
                if (code == UPDATE_CODE) {
                    DescriptionStep d = editRowDescription(rowsIn.get(i - 1).description(), programArea.row(i).description(), msgs,
                            dataChanged, check);
                    dataChanged = d.dataChanged();
                    check = d.check();
                    msgs = d.messages();
                    inputError = inputError || d.inputError();
                }
            } else if (code != ' ' && code != TypeListText.LOW_VALUE) {
                inputError = true;
                errors.setCharAt(i - 1, '1');
                bad = TypeListFlag.YES;
                msgs = msgs.move(TypeListLiterals.INVALID_ACTION_CODE);
            }
        }
        TypeListFlag selectionChanged;
        TypeListCommarea area = programArea;
        if (selected == programArea.rowSelected()) {
            selectionChanged = TypeListFlag.LOW_VALUES;
        } else {
            selectionChanged = TypeListFlag.YES;
            area = area.withRowSelected(selected);
        }
        if (moreThanOne) {
            inputError = true;
            msgs = msgs.move(TypeListLiterals.MORE_THAN_1_ACTION);
        }
        TypeListSelection selection = new TypeListSelection(flags, errors.toString(), rowsIn, actions, deletes, updates, valid, selected, bad,
                selectionChanged, dataChanged, check);
        return new ArrayStep(selection, area, msgs, inputError);
    }

    /** 1211-EDIT-ARRAY-DESC (lines 1060-1094) for the row marked 'U'. */
    @BusinessRule({"BR-COTRTLIC-011", "BR-COTRTLIC-033"})
    private static DescriptionStep editRowDescription(String descIn, String descShown, TypeListMessageArea messages,
            TypeListDataChange previousChange, TypeListDescriptionCheck previousCheck) {
        String in = TypeListText.trim(descIn);
        String shown = TypeListText.trim(descShown);
        if (TypeListText.upper(in).equals(TypeListText.upper(shown)) && in.length() == shown.length()) {
            return new DescriptionStep(TypeListDataChange.NO_CHANGES, previousCheck, messages.move(TypeListLiterals.NO_CHANGES_DETECTED), false);
        }
        AlphanumericEdit edit = editAlphanumericRequired(descIn, messages);
        return new DescriptionStep(TypeListDataChange.CHANGES, edit.check(), edit.messages(), edit.inputError());
    }

    record AlphanumericEdit(TypeListDescriptionCheck check, TypeListMessageArea messages, boolean inputError) {
    }

    /**
     * 1240-EDIT-ALPHANUM-REQD (lines 1181-1237) over the first 50 characters: empty is 'must be supplied', anything
     * left after converting letters and digits to spaces is 'numbers or alphabets only'. Both messages are only
     * written while no earlier message exists.
     */
    @BusinessRule({"BR-COTRTLIC-011", "BR-COTRTLIC-033"})
    static AlphanumericEdit editAlphanumericRequired(String value, TypeListMessageArea messages) {
        String field = TypeListText.pad(value, DESCRIPTION_EDIT_LENGTH);
        String name = TypeListText.trim(TypeListText.pad(TypeListLiterals.DESCRIPTION_FIELD_NAME, 25));
        if (TypeListText.isLowValues(field) || TypeListText.isSpaces(field) || TypeListText.trim(field).isEmpty()) {
            return new AlphanumericEdit(TypeListDescriptionCheck.BLANK, messages.moveIfOff(name + TypeListLiterals.MUST_BE_SUPPLIED), true);
        }
        StringBuilder converted = new StringBuilder(field.length());
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            converted.append(ALPHANUMERIC.indexOf(c) >= 0 ? ' ' : c);
        }
        if (TypeListText.trim(converted.toString()).isEmpty()) {
            return new AlphanumericEdit(TypeListDescriptionCheck.VALID, messages, false);
        }
        return new AlphanumericEdit(TypeListDescriptionCheck.NOT_OK, messages.moveIfOff(name + TypeListLiterals.ALPHANUMERIC_ONLY), true);
    }

    /** 1230-EDIT-DESC and its exit paragraph (lines 1142-1178). */
    @BusinessRule({"BR-COTRTLIC-006", "BR-COTRTLIC-009"})
    static Step editDescriptionFilter(String inTypeDesc, Step step) {
        TypeListFilters f = step.edits().filters();
        TypeListFilterState flag;
        String pattern = f.descFilter();
        if (TypeListText.isLowValues(inTypeDesc) || TypeListText.isSpaces(inTypeDesc)) {
            flag = TypeListFilterState.BLANK;
        } else {
            flag = TypeListFilterState.VALID;
            String built = "%" + TypeListText.trim(inTypeDesc) + "%";
            String written = built.length() > TypeListCriteria.DESC_FILTER_LENGTH ? built.substring(0, TypeListCriteria.DESC_FILTER_LENGTH) : built;
            pattern = written + pattern.substring(written.length());
        }
        TypeListCommarea area = step.programArea();
        String saved = area.typeDesc();
        TypeListFlag changed;
        if (inTypeDesc.equals(saved)
                || flag == TypeListFilterState.BLANK && (TypeListText.isLowValues(saved) || TypeListText.isSpaces(saved))) {
            changed = TypeListFlag.LOW_VALUES;
        } else {
            area = area.withPagingReset().withTypeDesc(inTypeDesc);
            changed = TypeListFlag.YES;
        }
        TypeListFilters filters = new TypeListFilters(f.inTypeCd(), inTypeDesc, f.typeFlag(), flag, f.typeChanged(), changed, f.typeCdFilter(), pattern);
        TypeListEdits e = step.edits();
        return new Step(new TypeListEdits(e.inputError(), e.protectRows(), filters, e.selection()), area, step.messages());
    }

    /** 1220-EDIT-TYPECD and its exit paragraph (lines 1096-1140). */
    @BusinessRule({"BR-COTRTLIC-005", "BR-COTRTLIC-009"})
    static Step editTypeFilter(String inTypeCd, Step step) {
        TypeListEdits e = step.edits();
        TypeListFilters f = e.filters();
        TypeListFilterState flag;
        String filter = f.typeCdFilter();
        boolean inputError = e.inputError();
        boolean protect = e.protectRows();
        TypeListMessageArea msgs = step.messages();
        if (TypeListText.isLowValues(inTypeCd) || TypeListText.isSpaces(inTypeCd) || "00".equals(inTypeCd)) {
            flag = TypeListFilterState.BLANK;
            filter = "00";
        } else if (!TypeListText.isNumeric(inTypeCd)) {
            inputError = true;
            flag = TypeListFilterState.NOT_OK;
            protect = true;
            msgs = msgs.move(TypeListLiterals.TYPE_FILTER_NOT_NUMERIC);
        } else {
            filter = inTypeCd;
            flag = TypeListFilterState.VALID;
        }
        TypeListCommarea area = step.programArea();
        String saved = area.typeCd();
        TypeListFlag changed;
        if (inTypeCd.equals(saved) || flag == TypeListFilterState.BLANK
                && ("00".equals(saved) || TypeListText.isLowValues(saved) || TypeListText.isSpaces(saved))) {
            changed = TypeListFlag.LOW_VALUES;
        } else {
            area = area.withPagingReset().withTypeCd(inTypeCd);
            changed = TypeListFlag.YES;
        }
        TypeListFilters filters = new TypeListFilters(inTypeCd, f.inTypeDesc(), flag, f.descFlag(), changed, f.descChanged(), filter, f.descFilter());
        return new Step(new TypeListEdits(inputError, protect, filters, e.selection()), area, msgs);
    }

    /** 1290-CROSS-EDITS runs the count only when at least one filter is valid (lines 1241-1246). */
    public static boolean needsCount(TypeListEdits edits) {
        return edits.filters().typeFlag() == TypeListFilterState.VALID || edits.filters().descFlag() == TypeListFilterState.VALID;
    }

    /**
     * 9100-CHECK-FILTERS result handling and 1290-CROSS-EDITS (lines 1239-1271, 1821-1836). A failed count leaves
     * the count at 0, so its database message is overwritten by 'No Records found for these filter conditions'
     * (reproduced, BR-COTRTLIC-008).
     */
    @BusinessRule("BR-COTRTLIC-008")
    public static Step crossEdit(Step step, TypeListCount count) {
        TypeListEdits e = step.edits();
        TypeListMessageArea msgs = step.messages();
        boolean inputError = e.inputError();
        int records = 0;
        if (count.status().isOk()) {
            records = count.count();
        } else {
            inputError = true;
            msgs = msgs.db2IfOff(TypeListLiterals.COUNT_FAILED, count.status());
        }
        if (records != 0) {
            return new Step(new TypeListEdits(inputError, e.protectRows(), e.filters(), e.selection()), step.programArea(), msgs);
        }
        TypeListFilters f = e.filters();
        TypeListFilterState typeFlag = f.typeFlag() == TypeListFilterState.VALID ? TypeListFilterState.NOT_OK : f.typeFlag();
        TypeListFilterState descFlag = f.descFlag() == TypeListFilterState.VALID ? TypeListFilterState.NOT_OK : f.descFlag();
        TypeListFilters filters = new TypeListFilters(f.inTypeCd(), f.inTypeDesc(), typeFlag, descFlag, f.typeChanged(), f.descChanged(),
                f.typeCdFilter(), f.descFilter());
        return new Step(new TypeListEdits(true, true, filters, e.selection()), step.programArea(),
                msgs.move(TypeListLiterals.NO_RECORDS_FOR_FILTERS));
    }
}
