package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import java.util.ArrayList;
import java.util.List;

/**
 * 1100-RECEIVE-SCREEN and the pure parts of 1200-EDIT-INPUTS (COTRTLIC.cbl:930-1268), in the legacy order: row
 * selections (with the edited description), the description filter, the type filter, then the empty-result check,
 * which needs the count query and is run by the use case.
 */
public final class InputEdits {

    /** LIT-ASTERISK PIC X(7) VALUE '*' (COTRTLIC.cbl:55). */
    static final String ASTERISK = "*";
    /** LIT-DELETE-FLAG / LIT-UPDATE-FLAG (COTRTLIC.cbl:58-59). */
    public static final String DELETE_FLAG = "D";
    public static final String UPDATE_FLAG = "U";
    /** WS-EDIT-VARIABLE-NAME for the row description (COTRTLIC.cbl:1083). */
    static final String DESCRIPTION_NAME = "Transaction Desc";
    /** LIT-ALL-ALPHANUM-FROM-X: upper, lower and digits (COTRTLIC.cbl:65-72). */
    static final String ALPHANUMERICS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private InputEdits() {
    }

    /**
     * 1100-RECEIVE-SCREEN: filters and selections as received; a row description of '*' or all spaces becomes
     * LOW-VALUES, any other is trimmed and left-justified in its 50 characters.
     */
    @BusinessRule("BR-COTRTLIC-031")
    public static EditResult receive(EditResult initial, ListScreenInput screen) {
        List<String> selections = new ArrayList<>();
        List<String> codes = new ArrayList<>();
        List<String> descs = new ArrayList<>();
        for (ScreenRowInput row : screen.rows()) {
            selections.add(row.select());
            codes.add(row.code());
            String desc = row.description();
            descs.add(Alphanumeric.equal(desc, ASTERISK) || Alphanumeric.isSpaces(desc)
                    ? Alphanumeric.lowValues(ListRow.DESCRIPTION_LENGTH)
                    : Alphanumeric.move(Alphanumeric.trim(desc), ListRow.DESCRIPTION_LENGTH));
        }
        return initial.withReceived(screen.typeFilter(), screen.descFilter(), selections, codes, descs);
    }

    /**
     * 1210-EDIT-ARRAY. The 'filter changed' test at the top runs before the filters are edited, while both change
     * switches still hold the INITIALIZE space, so it never clears the selections (BR-COTRTLIC-024, reproduced).
     */
    @BusinessRule({"BR-COTRTLIC-022", "BR-COTRTLIC-023", "BR-COTRTLIC-024"})
    public static EditStep editSelections(EditStep step) {
        EditResult e = step.edits().withCounts(0, 0, 0, 0);
        if (e.typeFilterChanged() == Indicator.YES || e.descFilterChanged() == Indicator.YES) {
            return step.with(e.withSelectionsCleared());
        }
        int none = 0;
        int deletes = 0;
        int updates = 0;
        for (String s : e.selections()) {
            if (Alphanumeric.isSpaces(s) || Alphanumeric.isLowValues(s)) {
                none++;
            } else if (s.equals(DELETE_FLAG)) {
                deletes++;
            } else if (s.equals(UPDATE_FLAG)) {
                updates++;
            }
        }
        e = e.withCounts(ListState.MAX_SCREEN_LINES - none, deletes, updates, deletes + updates);
        EditStep current = step.with(e);
        List<Boolean> errors = new ArrayList<>(e.selectErrors());
        int selected = 0;
        Indicator bad = Indicator.NO;
        for (int i = ListState.MAX_SCREEN_LINES; i >= 1; i--) {
            String s = e.selection(i);
            if (s.equals(DELETE_FLAG) || s.equals(UPDATE_FLAG)) {
                selected = i;
                if (e.moreThanOneAction()) {
                    errors.set(i - 1, true);
                    bad = Indicator.YES;
                }
                if (s.equals(UPDATE_FLAG)) {
                    current = editRowDescription(current, i);
                }
            } else if (!Alphanumeric.isSpaces(s) && !Alphanumeric.isLowValues(s)) {
                current = current.with(current.edits().withInputError()).with(current.message().overwrite(ReturnMessage.INVALID_ACTION_CODE));
                errors.set(i - 1, true);
                bad = Indicator.YES;
            }
        }
        ListState state = current.state();
        Indicator selectionChanged = Indicator.NO;
        if (selected != state.rowSelected()) {
            selectionChanged = Indicator.YES;
            state = state.withRowSelected(selected);
        }
        EditResult out = current.edits().withSelectionOutcome(errors, selected, bad, selectionChanged);
        ReturnMessage message = current.message();
        if (out.moreThanOneAction()) {
            out = out.withInputError();
            message = message.overwrite(ReturnMessage.MORE_THAN_1_ACTION);
        }
        return new EditStep(out, state, message);
    }

    /**
     * 1211-EDIT-ARRAY-DESC: an edited description equal to the stored one, ignoring case and surrounding spaces, only
     * sets 'No change detected' (not an error); any other must pass 1240-EDIT-ALPHANUM-REQD.
     */
    @BusinessRule({"BR-COTRTLIC-031", "BR-COTRTLIC-032"})
    static EditStep editRowDescription(EditStep step, int row) {
        String in = Alphanumeric.trim(step.edits().rowDescsIn().get(row - 1));
        String out = Alphanumeric.trim(step.state().row(row).description());
        if (Alphanumeric.equal(Alphanumeric.upperCase(in), Alphanumeric.upperCase(out)) && in.length() == out.length()) {
            return step.with(step.edits().withRowDescription(step.edits().rowDescription(), false))
                    .with(step.message().overwrite(ReturnMessage.NO_CHANGES_DETECTED));
        }
        return editAlphanumericRequired(step, step.edits().rowDescsIn().get(row - 1));
    }

    /** 1240-EDIT-ALPHANUM-REQD for the 50-character description; both messages only fill an empty error line. */
    @BusinessRule("BR-COTRTLIC-031")
    static EditStep editAlphanumericRequired(EditStep step, String field) {
        EditResult e = step.edits();
        if (Alphanumeric.isLowValues(field) || Alphanumeric.isSpaces(field) || Alphanumeric.trim(field).isEmpty()) {
            return step.with(e.withInputError().withRowDescription(DescriptionEdit.BLANK, true))
                    .with(step.message().ifOff(DESCRIPTION_NAME + " must be supplied."));
        }
        String rest = Alphanumeric.convert(field, ALPHANUMERICS, Alphanumeric.spaces(ALPHANUMERICS.length()));
        if (!Alphanumeric.trim(rest).isEmpty()) {
            return step.with(e.withInputError().withRowDescription(DescriptionEdit.NOT_OK, true))
                    .with(step.message().ifOff(DESCRIPTION_NAME + " can have numbers or alphabets only."));
        }
        return step.with(e.withRowDescription(DescriptionEdit.VALID, true));
    }

    /** 1230-EDIT-DESC and its exit paragraph: a 'contains' pattern, and a changed filter restarts paging. */
    @BusinessRule({"BR-COTRTLIC-011", "BR-COTRTLIC-012"})
    public static EditStep editDescFilter(EditStep step) {
        EditResult e = step.edits();
        String in = e.inTypeDesc();
        FilterEdit flag = FilterEdit.BLANK;
        String pattern = e.typeDescFilter();
        if (!Alphanumeric.isLowValues(in) && !Alphanumeric.isSpaces(in)) {
            flag = FilterEdit.VALID;
            pattern = Alphanumeric.move("%" + Alphanumeric.trim(in) + "%", EditResult.DESC_FILTER_LENGTH);
        }
        e = e.withDescFilter(flag, pattern);
        String saved = step.state().descFilter();
        if (in.equals(saved) || flag == FilterEdit.BLANK && (Alphanumeric.isLowValues(saved) || Alphanumeric.isSpaces(saved))) {
            return step.with(e.withDescFilterChanged(Indicator.NO));
        }
        return step.with(e.withDescFilterChanged(Indicator.YES)).with(step.state().withPagingInitialized().withDescFilter(in));
    }

    /** 1220-EDIT-TYPECD and its exit paragraph: blank or '00' is no filter, otherwise two digits. */
    @BusinessRule({"BR-COTRTLIC-010", "BR-COTRTLIC-012"})
    public static EditStep editTypeFilter(EditStep step) {
        EditResult e = step.edits();
        String in = e.inTypeCd();
        ReturnMessage message = step.message();
        FilterEdit flag;
        if (Alphanumeric.isLowValues(in) || Alphanumeric.isSpaces(in) || Alphanumeric.isZeros(in)) {
            flag = FilterEdit.BLANK;
            e = e.withTypeFilter(flag, "00");
        } else if (!Alphanumeric.isNumeric(in)) {
            flag = FilterEdit.NOT_OK;
            e = e.withInputError().withProtectSelectRows().withTypeFilter(flag, e.typeCdFilter());
            message = message.overwrite(ReturnMessage.TYPE_FILTER_NOT_NUMERIC);
        } else {
            flag = FilterEdit.VALID;
            e = e.withTypeFilter(flag, in);
        }
        String saved = step.state().typeFilter();
        boolean savedBlank = Alphanumeric.isZeros(saved) || Alphanumeric.isLowValues(saved) || Alphanumeric.isSpaces(saved);
        if (in.equals(saved) || flag == FilterEdit.BLANK && savedBlank) {
            return new EditStep(e.withTypeFilterChanged(Indicator.NO), step.state(), message);
        }
        return new EditStep(e.withTypeFilterChanged(Indicator.YES), step.state().withPagingInitialized().withTypeFilter(in), message);
    }

    /** 1290-CROSS-EDITS once the rows matching the valid filters are counted: none is an input error. */
    @BusinessRule("BR-COTRTLIC-013")
    public static EditStep rejectFiltersWithoutRows(EditStep step, int count) {
        if (count != 0) {
            return step;
        }
        EditResult e = step.edits().withInputError();
        e = e.withFilterEdits(e.typeFilter() == FilterEdit.VALID ? FilterEdit.NOT_OK : e.typeFilter(),
                e.descFilter() == FilterEdit.VALID ? FilterEdit.NOT_OK : e.descFilter()).withProtectSelectRows();
        return step.with(e).with(step.message().overwrite(ReturnMessage.NO_RECORDS_FOR_FILTERS));
    }

    /** The 1290-CROSS-EDITS entry test: the count runs only when at least one filter is valid. */
    public static boolean needsCount(EditResult e) {
        return e.typeFilter() == FilterEdit.VALID || e.descFilter() == FilterEdit.VALID;
    }
}
