package com.example.carddemo.poc.typelist.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.platform.cobol.Alphanumeric;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.NumericChars;
import net.jqwik.api.constraints.StringLength;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeListDomainTest {

    @Test
    @DisplayName("BR-COTRTLIC-004 PF13-PF24 are stored as PF1-PF12; PF10 is accepted only with an action pending")
    void keys() {
        assertThat(Aid.stored(AttentionKey.DFHPF20)).isEqualTo(Aid.PFK08);
        assertThat(Aid.stored(AttentionKey.DFHPF24)).isEqualTo(Aid.PFK12);
        assertThat(Aid.PFK04.accepted(ListState.initialized())).isEqualTo(Aid.ENTER);
        assertThat(Aid.PFK10.accepted(ListState.initialized())).isEqualTo(Aid.ENTER);
        assertThat(Aid.PFK10.accepted(ListState.initialized().withUpdateFlag(Indicator.YES))).isEqualTo(Aid.PFK10);
        assertThat(Aid.PFK07.accepted(ListState.initialized())).isEqualTo(Aid.PFK07);
    }

    @Test
    @DisplayName("BR-COTRTLIC-008 BR-COTRTLIC-016 BR-COTRTLIC-017 the page number is one unsigned digit")
    void pageDigit() {
        assertThat(ListState.MAX_SCREEN_LINES).isEqualTo(7);
        ListState nine = ListState.initialized().withScreenNum(9);
        assertThat(nine.pageDown().screenNum()).isZero();
        assertThat(ListState.initialized().pageUp().screenNum()).isEqualTo(1);
        assertThat(nine.pageUp().screenNum()).isEqualTo(8);
    }

    @Test
    @DisplayName("BR-COTRTLIC-036 the long message: trimmed action, ' SQLCODE:', ----9, a space, 720 bytes of text")
    void db2Message() {
        Db2ErrorMessage m = Db2ErrorMessage.compose("Delete failed with message:", SqlOutcome.DELETE_RESTRICTED,
                new FormattedSqlText(0, "TEXT"));
        assertThat(m.longText()).hasSize(800).startsWith("Delete failed with message: SQLCODE: -532 TEXT ");
        assertThat(m.toReturnMessage().text()).isEqualTo(Alphanumeric.move("Delete failed with message: SQLCODE: -532 TEXT", 75));
        Db2ErrorMessage failedFormatting = Db2ErrorMessage.compose("Update failed with", -1, new FormattedSqlText(8, "IGNORED"));
        assertThat(failedFormatting.longText()).startsWith("Update failed with SQLCODE:   -1 DSNTIAC CD08 ");
    }

    @Property(tries = 50)
    void br_cotrtlic_036_dsntiac_return_code_is_shown_as_two_digits(@ForAll @IntRange(min = 1, max = 999) int rc) {
        String text = Db2ErrorMessage.compose("A", 100, new FormattedSqlText(rc, "x")).longText();
        assertThat(text).startsWith("A SQLCODE:  100 DSNTIAC CD" + String.format("%02d", rc % 100) + " ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-036 STRING does not pad: a shorter second message keeps the tail of the first")
    void stringIntoKeepsResidue() {
        FormattedSqlText first = new FormattedSqlText(0, Alphanumeric.move("", 700) + "TAILTAILTAILTAILTAIL");
        Db2ErrorMessage count = Db2ErrorMessage.initial().stringInto("Error reading TRANSACTION_TYPE table ", -1, first);
        Db2ErrorMessage priming = count.stringInto("Db2 access failure. ", -1, new FormattedSqlText(0, ""));
        assertThat(priming.longText()).startsWith("Db2 access failure. SQLCODE:   -1 ");
        assertThat(priming.longText().substring(754, 771)).isEqualTo(count.longText().substring(754, 771));
        assertThat(priming.longText().substring(754, 771)).isNotBlank();
    }

    @Test
    @DisplayName("BR-COTRTLIC-039 the information line is centred with (45 - length) / 2 + 1")
    void centring() {
        assertThat(InfoMessage.REC_ACTIONS.centred()).isEqualTo("  Type U to update, D to delete any record   ");
        assertThat(InfoMessage.UPDATE_SUCCESS.centred()).isEqualTo("         HIGHLIGHTED row was updated         ");
        assertThat(InfoMessage.DELETE.centred()).isEqualTo(InfoMessage.DELETE.text());
    }

    @Property(tries = 100)
    void br_cotrtlic_039_centred_text_keeps_its_content(@ForAll @StringLength(min = 1, max = 45) @NumericChars String text) {
        InfoMessage m = new InfoMessage(Alphanumeric.move(text, 45));
        String centred = m.centred();
        assertThat(centred).hasSize(45);
        assertThat(centred.strip()).isEqualTo(text);
        int lead = centred.indexOf(text);
        assertThat(lead).isEqualTo((45 - text.length()) / 2);
    }

    @Test
    @DisplayName("BR-COTRTLIC-040 header date mm/dd/yy and time hh:mm:ss")
    void header() {
        LocalDateTime now = LocalDateTime.of(2026, 1, 2, 23, 4, 5);
        assertThat(ScreenComposer.currentDate(now)).isEqualTo("01/02/26");
        assertThat(ScreenComposer.currentTime(now)).isEqualTo("23:04:05");
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 the 'filter changed' test at the top of 1210 never fires: selections survive")
    void deadSelectionReset() {
        EditResult received = InputEdits.receive(EditResult.initial(), screen("D", " "));
        EditStep step = InputEdits.editSelections(new EditStep(received, ListState.initialized(), ReturnMessage.off()));
        assertThat(step.edits().selection(1)).isEqualTo("D");
        assertThat(step.edits().deletesRequested()).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTLIC-031 BR-COTRTLIC-032 description edit: case and spaces ignored, '*' is empty, alphanumerics only")
    void descriptionEdit() {
        ListState state = ListState.initialized().withRow(1, new ListRow("02", Alphanumeric.move("PAYMENT", 50)));
        EditStep same = edit(state, "  payment ");
        assertThat(same.message().is(ReturnMessage.NO_CHANGES_DETECTED)).isTrue();
        assertThat(same.edits().inputError()).isFalse();
        assertThat(same.edits().changesOccurred()).isFalse();
        EditStep longer = edit(state, "PAYMENTS 2");
        assertThat(longer.edits().rowDescription()).isEqualTo(DescriptionEdit.VALID);
        assertThat(longer.edits().changesOccurred()).isTrue();
        EditStep star = edit(state, "*");
        assertThat(star.edits().rowDescription()).isEqualTo(DescriptionEdit.BLANK);
        assertThat(star.message().is("Transaction Desc must be supplied.")).isTrue();
        EditStep symbol = edit(state, "PAY/MENT");
        assertThat(symbol.edits().rowDescription()).isEqualTo(DescriptionEdit.NOT_OK);
        assertThat(symbol.message().is("Transaction Desc can have numbers or alphabets only.")).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-011 BR-COTRTLIC-012 filter edits and the cursor's host variables")
    void filterEdits() {
        EditResult received = InputEdits.receive(EditResult.initial(), new ListScreenInput("05", Alphanumeric.move(" FUND ", 50),
                ListScreenInput.lowValues().rows()));
        ListState onPage3 = ListState.initialized().withScreenNum(3).withFirstTrCode("15");
        EditStep step = InputEdits.editTypeFilter(InputEdits.editDescFilter(new EditStep(received, onPage3, ReturnMessage.off())));
        CursorFilter filter = CursorFilter.of(step.edits());
        assertThat(filter.byType()).isTrue();
        assertThat(filter.typeCode()).isEqualTo("05");
        assertThat(filter.byDescription()).isTrue();
        assertThat(filter.descriptionPattern()).isEqualTo(Alphanumeric.move("%FUND%", 52));
        assertThat(step.state().screenNum()).isZero();
        assertThat(step.state().firstTrCode()).isEqualTo("  ");
        assertThat(step.edits().typeFilterChanged()).isEqualTo(Indicator.YES);
    }

    @Test
    @DisplayName("BR-COTRTLIC-013 a zero count turns the valid filters into errors and protects the rows")
    void zeroCount() {
        EditResult e = EditResult.initial().withTypeFilter(FilterEdit.VALID, "09").withDescFilter(FilterEdit.BLANK, "");
        EditStep out = InputEdits.rejectFiltersWithoutRows(new EditStep(e, ListState.initialized(), ReturnMessage.off()), 0);
        assertThat(out.edits().typeFilter()).isEqualTo(FilterEdit.NOT_OK);
        assertThat(out.edits().descFilter()).isEqualTo(FilterEdit.BLANK);
        assertThat(out.edits().protectSelectRows()).isTrue();
        assertThat(out.message().is(ReturnMessage.NO_RECORDS_FOR_FILTERS)).isTrue();
    }

    private static EditStep edit(ListState state, String description) {
        ListScreenInput in = screen("U", description);
        EditResult received = InputEdits.receive(EditResult.initial(), in);
        return InputEdits.editSelections(new EditStep(received, state, ReturnMessage.off()));
    }

    private static ListScreenInput screen(String select, String description) {
        List<ScreenRowInput> rows = new ArrayList<>(ListScreenInput.lowValues().rows());
        rows.set(0, new ScreenRowInput(select, "02", Alphanumeric.move(description, 50)));
        return new ListScreenInput(Alphanumeric.lowValues(2), Alphanumeric.lowValues(50), rows);
    }
}
