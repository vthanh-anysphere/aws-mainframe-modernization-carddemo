package com.carddemo.modernization.transactiontypelist.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeListDomainTest {

    private static TypeListInputEdits.Step edited(TypeListMapInput map) {
        return TypeListInputEdits.receiveAndEdit(map, TypeListCommarea.firstPage(), TypeListMessageArea.initial());
    }

    private static TypeListMapInput filters(String type, String desc) {
        TypeListMapInput empty = TypeListMapInput.empty();
        return new TypeListMapInput(TypeListText.pad(type, 2), TypeListText.pad(desc, 50), empty.rows());
    }

    @Test
    @DisplayName("BR-COTRTLIC-026 database messages: trimmed action, ' SQLCODE:', ----9 code, a space and the text, cut to 75")
    void db2MessageFormat() {
        TypeListMessageArea msgs = TypeListMessageArea.initial().db2("C-TR-TYPE-FORWARD Open", new TypeListSqlStatus(-204, "x".repeat(100)));
        assertThat(msgs.returnMsg()).isEqualTo(("C-TR-TYPE-FORWARD Open SQLCODE: -204 " + "x".repeat(100)).substring(0, 75));
        assertThat(TypeListMessageArea.sqlcodeText(100)).isEqualTo("  100");
        assertThat(TypeListMessageArea.sqlcodeText(-30081)).isEqualTo("  -81");
        assertThat(TypeListMessageArea.sqlcodeText(0)).isEqualTo("    0");
    }

    @Test
    @DisplayName("BR-COTRTLIC-026 the long message is not cleared before STRING: a shorter second message keeps the tail")
    void longMessageOverwritesLeft() {
        TypeListMessageArea first = TypeListMessageArea.initial().db2("A long action text", new TypeListSqlStatus(-1, "first text"));
        TypeListMessageArea second = first.db2("B", new TypeListSqlStatus(-2, ""));
        assertThat(second.longMsg()).startsWith("B SQLCODE:   -2 ");
        assertThat(second.longMsg()).hasSize(800);
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 first message wins for guarded sets, MOVE always overwrites")
    void messagePrecedence() {
        TypeListMessageArea msgs = TypeListMessageArea.initial().moveIfOff("first").moveIfOff("second");
        assertThat(msgs.is("first")).isTrue();
        assertThat(msgs.move("third").is("third")).isTrue();
        assertThat(msgs.db2IfOff("x", TypeListSqlStatus.NOT_FOUND).is("first")).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 the information text is centred at (45 - length) / 2 + 1")
    void centring() {
        assertThat(TypeListScreenBuilder.centred("HIGHLIGHTED row was updated")).isEqualTo(" ".repeat(9) + "HIGHLIGHTED row was updated" + " ".repeat(9));
        assertThat(TypeListScreenBuilder.centred("Delete HIGHLIGHTED row ? Press F10 to confirm")).hasSize(45).startsWith("Delete");
    }

    @Test
    @DisplayName("BR-COTRTLIC-021 PIC 9(1): 9 + 1 leaves 0 and 0 - 1 leaves 1")
    void pageNumberPicture() {
        assertThat(TypeListPageNumber.next(9)).isZero();
        assertThat(TypeListPageNumber.next(1)).isEqualTo(2);
        assertThat(TypeListPageNumber.previous(0)).isEqualTo(1);
        assertThat(TypeListPageNumber.previous(2)).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 type filter: blank and 00 are no filter, two digits filter, anything else is an error")
    void typeFilterEdit() {
        assertThat(edited(filters("  ", "")).edits().filters().typeFlag()).isEqualTo(TypeListFilterState.BLANK);
        assertThat(edited(filters("00", "")).edits().filters().typeCdFilter()).isEqualTo("00");
        TypeListInputEdits.Step valid = edited(filters("42", ""));
        assertThat(valid.edits().filters().typeFlag()).isEqualTo(TypeListFilterState.VALID);
        assertThat(valid.edits().filters().typeChanged()).isEqualTo(TypeListFlag.YES);
        TypeListInputEdits.Step bad = edited(filters("4 ", ""));
        assertThat(bad.edits().inputError()).isTrue();
        assertThat(bad.edits().protectRows()).isTrue();
        assertThat(bad.messages().is(TypeListLiterals.TYPE_FILTER_NOT_NUMERIC)).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-006 the description filter becomes '%text%' in the 52-byte host variable, with no character edit")
    void descriptionFilterPattern() {
        TypeListInputEdits.Step step = edited(filters("", "  a%b_c "));
        TypeListCriteria criteria = step.edits().filters().criteria();
        assertThat(criteria.descFlag()).isEqualTo(TypeListFilterState.VALID);
        assertThat(TypeListText.trim(criteria.descFilter())).isEqualTo("%a%b_c%");
        assertThat(criteria.descFilter()).hasSize(TypeListCriteria.DESC_FILTER_LENGTH);
        TypeListInputEdits.Step full = edited(filters("", "x".repeat(50)));
        assertThat(full.edits().filters().criteria().descFilter()).isEqualTo("%" + "x".repeat(50) + "%");
    }

    @Test
    @DisplayName("BR-COTRTLIC-009 a changed filter resets paging; the selection is kept")
    void filterChangeResetsPaging() {
        List<TypeListMapInput.Row> rows = new ArrayList<>(TypeListMapInput.empty().rows());
        rows.set(0, TypeListMapInput.Row.of("D", "08", "Type 8"));
        TypeListMapInput map = new TypeListMapInput(TypeListText.pad("08", 2), TypeListText.pad("", 50), rows);
        TypeListCommarea area = TypeListCommarea.firstPage().withFirstTrCode("08").withScreenNum(2);
        TypeListInputEdits.Step step = TypeListInputEdits.receiveAndEdit(map, area, TypeListMessageArea.initial());
        assertThat(step.programArea().firstTrCode()).isEqualTo("  ");
        assertThat(step.programArea().screenNum()).isZero();
        assertThat(step.edits().selection().deletesRequested()).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTLIC-008 cross edit: zero rows marks the valid filters in error and protects the rows")
    void crossEditNoRows() {
        TypeListInputEdits.Step step = TypeListInputEdits.crossEdit(edited(filters("42", "abc")), TypeListCount.of(0));
        assertThat(step.edits().filters().typeFlag()).isEqualTo(TypeListFilterState.NOT_OK);
        assertThat(step.edits().filters().descFlag()).isEqualTo(TypeListFilterState.NOT_OK);
        assertThat(step.edits().protectRows()).isTrue();
        assertThat(step.messages().is(TypeListLiterals.NO_RECORDS_FOR_FILTERS)).isTrue();
        TypeListInputEdits.Step some = TypeListInputEdits.crossEdit(edited(filters("42", "")), TypeListCount.of(1));
        assertThat(some.edits().inputError()).isFalse();
    }

    @Test
    @DisplayName("BR-COTRTLIC-011 BR-COTRTLIC-033 description edit: required, then letters, digits and spaces only")
    void alphanumericEdit() {
        TypeListMessageArea none = TypeListMessageArea.initial();
        assertThat(TypeListInputEdits.editAlphanumericRequired("Abc 123", none).check()).isEqualTo(TypeListDescriptionCheck.VALID);
        assertThat(TypeListInputEdits.editAlphanumericRequired("Abc-123", none).check()).isEqualTo(TypeListDescriptionCheck.NOT_OK);
        assertThat(TypeListInputEdits.editAlphanumericRequired(TypeListText.lowValues(50), none).check()).isEqualTo(TypeListDescriptionCheck.BLANK);
        assertThat(TypeListInputEdits.editAlphanumericRequired("é", none).messages().is("Transaction Desc can have numbers or alphabets only."))
                .isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-030 a low-values action field counts as no action")
    void lowValueSelectIsNoAction() {
        TypeListInputEdits.Step step = edited(TypeListMapInput.empty());
        assertThat(step.edits().selection().actionsRequested()).isZero();
        assertThat(step.edits().inputError()).isFalse();
        assertThat(TypeListInputEdits.DELETE_CODE).isEqualTo('D');
        assertThat(TypeListInputEdits.UPDATE_CODE).isEqualTo('U');
    }

    @Test
    @DisplayName("BR-COTRTLIC-002 CICS AIDs: PF13..PF24 are PF1..PF12, CLEAR and PA keys are their own AIDs")
    void aidMapping() {
        assertThat(TypeListAid.of(TypeListKey.PF13)).isEqualTo(TypeListAid.PFK01);
        assertThat(TypeListAid.of(TypeListKey.PF22)).isEqualTo(TypeListAid.PFK10);
        assertThat(TypeListAid.of(TypeListKey.ENTER)).isEqualTo(TypeListAid.ENTER);
        assertThat(TypeListAid.of(TypeListKey.CLEAR)).isEqualTo(TypeListAid.CLEAR);
    }

    @Test
    @DisplayName("BR-COTRTLIC-027 BR-COTRTLIC-029 the program area is exactly 7 rows of 2 + 50 characters and is immutable")
    void programAreaShape() {
        TypeListCommarea area = TypeListCommarea.initialized();
        assertThat(area.rows()).hasSize(7);
        assertThatThrownBy(() -> area.withRows(Collections.nCopies(8, TypeListRow.SPACES))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TypeListRow("1", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThat(area.withRow(2, TypeListRow.fetched("02", "x")).row(2).description()).hasSize(50);
        assertThat(TypeListCommarea.firstPage().isFirstPage()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-031 BR-COTRTLIC-034 program names, transaction ids and message texts are the legacy literals")
    void literals() {
        assertThat(TypeListLiterals.THIS_PROGRAM).isEqualTo("COTRTLIC");
        assertThat(TypeListLiterals.THIS_TRANID).isEqualTo("CTLI");
        assertThat(TypeListLiterals.ADMIN_PROGRAM).isEqualTo("COADM01C");
        assertThat(TypeListLiterals.ADMIN_TRANID).isEqualTo("CA00");
        assertThat(TypeListLiterals.ADD_PROGRAM).isEqualTo("COTRTUPC");
        assertThat(TypeListLiterals.ADD_TRANID).isEqualTo("CTTU");
        assertThat(TypeListLiterals.INFORM_DELETE_SUCCESS).isEqualTo("HIGHLIGHTED row deleted.Hit Enter to continue");
        assertThat(TypeListLiterals.NO_RECORDS_FOUND).isEqualTo("No records found for this search condition.");
        assertThat(TypeListLiterals.TYPE_FILTER_NOT_NUMERIC).isEqualTo("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER");
    }

    @Test
    @DisplayName("BR-COTRTLIC-028 the cursor goes to the first flagged field in map order, else to TRTYPE")
    void cursorResolution() {
        TypeListMapField plain = TypeListMapField.untouched(1);
        List<TypeListScreen.Row> rows = new ArrayList<>(Collections.nCopies(7, new TypeListScreen.Row(plain, plain, plain)));
        TypeListScreen none = new TypeListScreen("CTLI", "COTRTLIC", "", "", "", "", "1  ", plain, plain, rows, plain, "");
        assertThat(none.cursorField()).isEqualTo("TRTYPE");
        rows.set(4, new TypeListScreen.Row(plain, plain, plain.withCursor()));
        rows.set(5, new TypeListScreen.Row(plain.withCursor(), plain, plain));
        TypeListScreen two = new TypeListScreen("CTLI", "COTRTLIC", "", "", "", "", "1  ", plain, plain, rows, plain, "");
        assertThat(two.cursorField()).isEqualTo("TRTYPD5");
    }

    @Test
    @DisplayName("BR-COTRTLIC-007 text helpers: TRIM removes spaces only, UPPER-CASE changes a-z only")
    void textHelpers() {
        assertThat(TypeListText.trim("  ab  ")).isEqualTo("ab");
        assertThat(TypeListText.trim("    ")).isEmpty();
        assertThat(TypeListText.upper("abé")).isEqualTo("ABé");
        assertThat(TypeListText.isNumeric("0a")).isFalse();
        assertThat(TypeListText.isNumeric("09")).isTrue();
    }
}
