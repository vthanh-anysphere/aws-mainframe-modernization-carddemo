package com.example.carddemo.poc.typeupdate.domain;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InputEditsTest {

    private static final ReturnMessage OFF = ReturnMessage.off();

    private static ProgramState shown(String type, String description) {
        TypeDetails old = TypeDetails.initialized().withType(type).withDescription(description);
        return ProgramState.initialized().withAction(ChangeAction.SHOW_DETAILS).withOldDetails(old);
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 '*' or blank is not entered (LOW-VALUES); anything else is trimmed and left-aligned")
    void capture() {
        ProgramState state = ProgramState.initialized();
        ProgramState star = InputEdits.storeMapInNew(state, CcardAid.ENTER, "* ", Alphanumeric.spaces(50));
        assertThat(star.newDetails().type()).isEqualTo(Alphanumeric.lowValues(2));
        assertThat(star.newDetails().description()).isEqualTo(Alphanumeric.lowValues(50));
        ProgramState typed = InputEdits.storeMapInNew(state, CcardAid.ENTER, " 7", Alphanumeric.move("  ADJUSTMENT  ", 50));
        assertThat(typed.newDetails().type()).isEqualTo("7 ");
        assertThat(typed.newDetails().description()).isEqualTo(Alphanumeric.move("ADJUSTMENT", 50));
        // '*' only counts in position 1: "*X" is kept as typed
        assertThat(InputEdits.storeMapInNew(state, CcardAid.ENTER, "*X", Alphanumeric.spaces(50)).newDetails().type()).isEqualTo("*X");
    }

    @Test
    @DisplayName("BR-COTRTUPC-018 on the not-found screen Enter with the same code keeps the captured values")
    void sameCodeKeepsCapture() {
        ProgramState notFound = ProgramState.initialized().withAction(ChangeAction.DETAILS_NOT_FOUND)
                .withNewDetails(TypeDetails.initialized().withType("99").withDescription(Alphanumeric.lowValues(50)));
        assertThat(InputEdits.storeMapInNew(notFound, CcardAid.ENTER, "99", Alphanumeric.move("TYPED", 50))).isEqualTo(notFound);
        assertThat(InputEdits.storeMapInNew(notFound, CcardAid.PFK05, "99", Alphanumeric.move("TYPED", 50)).newDetails().description())
                .isEqualTo(Alphanumeric.move("TYPED", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-010 BR-COTRTUPC-011 BR-COTRTUPC-012 code edits and their messages, first message wins")
    void codeEdits() {
        // COTRTUPC.cbl:921-927, 941-946, 959-964
        assertThat(InputEdits.editNumericRequired("Tran Type code", Alphanumeric.lowValues(2), OFF))
                .isEqualTo(new InputEdits.Edit('B', true, ReturnMessage.of("Tran Type code must be supplied.")));
        assertThat(InputEdits.editNumericRequired("Tran Type code", "1A", OFF))
                .isEqualTo(new InputEdits.Edit('0', true, ReturnMessage.of("Tran Type code must be numeric.")));
        assertThat(InputEdits.editNumericRequired("Tran Type code", "00", OFF))
                .isEqualTo(new InputEdits.Edit('0', true, ReturnMessage.of("Tran Type code must not be zero.")));
        ReturnMessage earlier = ReturnMessage.of("No input received");
        assertThat(InputEdits.editNumericRequired("Tran Type code", "1A", earlier).message()).isEqualTo(earlier);
        assertThat(InputEdits.editNumericRequired("Tran Type code", "7 ", OFF)).isEqualTo(new InputEdits.Edit('\0', false, OFF));
    }

    @Test
    @DisplayName("BR-COTRTUPC-013 a valid code is stored as two digits; sign and fraction are dropped")
    void normalise() {
        assertThat(InputEdits.editTranType("5 ", OFF).type()).isEqualTo("05");
        assertThat(InputEdits.editTranType("-1", OFF).type()).isEqualTo("01");
        assertThat(InputEdits.editTranType("1.", OFF).type()).isEqualTo("01");
        assertThat(InputEdits.editTranType(".5", OFF).type()).isEqualTo("00");
        assertThat(InputEdits.editTranType("AB", OFF).type()).isEqualTo("AB");
    }

    @Property
    @Label("BR-COTRTUPC-013 every code 1-99 typed without zero padding is looked up as its two-digit form")
    void normaliseAll(@ForAll @IntRange(min = 1, max = 99) int code) {
        String typed = Alphanumeric.move(Integer.toString(code), 2);
        String expected = code < 10 ? "0" + code : Integer.toString(code);
        assertThat(InputEdits.editTranType(typed, OFF).type()).isEqualTo(expected);
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 BR-COTRTUPC-023 description: required, letters, digits and spaces only")
    void descriptionEdits() {
        // COTRTUPC.cbl:864-869, 891-896
        assertThat(InputEdits.editAlphanumericRequired("Transaction Desc", Alphanumeric.lowValues(50), OFF))
                .isEqualTo(new InputEdits.Edit('B', true, ReturnMessage.of("Transaction Desc must be supplied.")));
        for (String bad : new String[] {"SALES-DRAFT", "A/B", "R&D", "NO."}) {
            assertThat(InputEdits.editAlphanumericRequired("Transaction Desc", Alphanumeric.move(bad, 50), OFF))
                    .isEqualTo(new InputEdits.Edit('0', true, ReturnMessage.of("Transaction Desc can have numbers or alphabets only.")));
        }
        // DB2LTCAT.ctl:33 text, letters and spaces
        assertThat(InputEdits.editAlphanumericRequired("Transaction Desc", Alphanumeric.move("ZERO DOLLAR AUTHORIZATION 2", 50), OFF).inputError())
                .isFalse();
    }

    @Test
    @DisplayName("BR-COTRTUPC-021 comparison ignores case and surrounding spaces, but not inner differences")
    void compare() {
        ProgramState state = shown("01", "PURCHASE");
        ProgramState same = state.withNewDetails(TypeDetails.initialized().withType("01").withDescription("purchase"));
        assertThat(InputEdits.compareOldNew(same, OFF))
                .isEqualTo(new InputEdits.Comparison('0', ReturnMessage.of("No change detected with respect to values fetched.")));
        ProgramState changed = state.withNewDetails(TypeDetails.initialized().withType("01").withDescription("PURCHASES"));
        assertThat(InputEdits.compareOldNew(changed, OFF)).isEqualTo(new InputEdits.Comparison('1', OFF));
        ReturnMessage earlier = ReturnMessage.of("Invalid key pressed");
        assertThat(InputEdits.compareOldNew(changed, earlier)).isEqualTo(new InputEdits.Comparison('0', earlier));
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 BR-COTRTUPC-025 a rejected code ends as 'no details fetched'; valid changes end as N")
    void editSequence() {
        InputEdits.Edited rejected = InputEdits.editMapInputs(
                ProgramState.initialized().withAction(ChangeAction.DETAILS_NOT_FETCHED)
                        .withNewDetails(TypeDetails.initialized().withType("1A")),
                EditFlags.initialized(), OFF, CcardAid.ENTER, "1A");
        assertThat(rejected.state().action()).isEqualTo(ChangeAction.DETAILS_NOT_FETCHED);
        assertThat(rejected.flags().tranFilterNotOk()).isTrue();

        ProgramState edited = shown("01", "PURCHASE").withNewDetails(TypeDetails.initialized().withType("01").withDescription("PURCHASES"));
        InputEdits.Edited ok = InputEdits.editMapInputs(edited, EditFlags.initialized(), OFF, CcardAid.ENTER, "01");
        assertThat(ok.state().action()).isEqualTo(ChangeAction.CHANGES_OK_NOT_CONFIRMED);
        assertThat(ok.message().isOff()).isTrue();
    }
}
