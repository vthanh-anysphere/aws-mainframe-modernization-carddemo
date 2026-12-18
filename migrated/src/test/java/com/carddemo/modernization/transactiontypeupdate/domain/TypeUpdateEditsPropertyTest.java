package com.carddemo.modernization.transactiontypeupdate.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import java.util.Locale;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Label;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** Properties of the field edits and message lines of COTRTUPC, each against an oracle written from the rule text. */
class TypeUpdateEditsPropertyTest {

    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    private static TypeUpdateWork work(String type, String description) {
        return TypeUpdateWork.start(CardDemoCommarea.initial(),
                TypeUpdateCommarea.initial().withNew(type, TypeUpdateText.fit(description, TypeUpdateCommarea.DESCRIPTION_WIDTH)),
                TypeUpdateKey.ENTER);
    }

    @Provide
    Arbitrary<String> digitsAndSpaces() {
        return Arbitraries.strings().withChars("0123456789 ").ofLength(2);
    }

    @Property
    @Label("BR-COTRTUPC-009: a code of digits and spaces is blank, zero or valid by its numeric value")
    void codeOfDigitsAndSpaces(@ForAll("digitsAndSpaces") String code) {
        TypeUpdateEdits.Edited e = TypeUpdateEdits.editNumericRequired(work(code, ""), TypeUpdateMessages.TRAN_TYPE_CODE, code);
        String digits = code.replace(" ", "");
        if (digits.isEmpty()) {
            assertThat(e.flag()).isEqualTo(TypeUpdateFlag.BLANK);
            assertThat(e.work().returnMessage()).startsWith("Tran Type code must be supplied.");
        } else if (Integer.parseInt(digits) == 0) {
            assertThat(e.flag()).isEqualTo(TypeUpdateFlag.NOT_OK);
            assertThat(e.work().returnMessage()).startsWith("Tran Type code must not be zero.");
        } else {
            assertThat(e.flag()).isEqualTo(TypeUpdateFlag.VALID);
            assertThat(e.work().inputError()).isFalse();
        }
    }

    @Provide
    Arbitrary<String> withLetter() {
        Arbitrary<Character> letter = Arbitraries.chars().with("ABEFGHIJKLMNOPQSTUVWXYZabxyz");
        Arbitrary<Character> other = Arbitraries.chars().with("0123456789 ABZ");
        return Combinators.combine(letter, other, Arbitraries.of(true, false))
                .as((l, o, first) -> first ? "" + l + o : "" + o + l);
    }

    @Property
    @Label("BR-COTRTUPC-009: a code with a letter is not numeric")
    void codeWithLetterIsNotNumeric(@ForAll("withLetter") String code) {
        TypeUpdateEdits.Edited e = TypeUpdateEdits.editNumericRequired(work(code, ""), TypeUpdateMessages.TRAN_TYPE_CODE, code);
        assertThat(e.flag()).isEqualTo(TypeUpdateFlag.NOT_OK);
        assertThat(e.work().returnMessage()).startsWith("Tran Type code must be numeric.");
    }

    @Provide
    Arbitrary<String[]> signedForms() {
        Arbitrary<Integer> digit = Arbitraries.integers().between(1, 9);
        Arbitrary<String> form = Arbitraries.of("-d", "+d", "d.", "d-", "d+", " d", "d ", ".d");
        return Combinators.combine(digit, form).as((d, f) -> new String[] {f.replace("d", String.valueOf(d)), String.valueOf(d), f});
    }

    @Property
    @Label("BR-COTRTUPC-010: signed and decimal forms are stored as the unsigned whole part in two digits")
    void signedFormsStoreWholePart(@ForAll("signedForms") String[] sample) {
        String code = sample[0];
        TypeUpdateWork w = TypeUpdateEdits.editTrantype(work(code, ""));
        assertThat(w.typeFlag()).isEqualTo(TypeUpdateFlag.VALID);
        String expected = sample[2].startsWith(".") ? "00" : "0" + sample[1];
        assertThat(w.program().newType()).isEqualTo(expected);
    }

    @Provide
    Arbitrary<String> alphanumericText() {
        return Arbitraries.strings().withChars(ALNUM + " ").ofMinLength(1).ofMaxLength(50)
                .filter(s -> !s.isBlank());
    }

    @Property
    @Label("BR-COTRTUPC-019 BR-COTRTUPC-042: letters, digits and spaces are accepted in the description")
    void alphanumericDescriptionAccepted(@ForAll("alphanumericText") String text) {
        String value = TypeUpdateText.fit(text, 50);
        TypeUpdateEdits.Edited e = TypeUpdateEdits.editAlphanumRequired(work("01", text), TypeUpdateMessages.TRANSACTION_DESC, value);
        assertThat(e.flag()).isEqualTo(TypeUpdateFlag.VALID);
        assertThat(e.work().messageOff()).isTrue();
    }

    @Property
    @Label("BR-COTRTUPC-019 BR-COTRTUPC-042: any other character rejects the description")
    void otherCharacterRejected(@ForAll("alphanumericText") String text, @ForAll("otherCharacter") char bad,
            @ForAll("position") int position) {
        int at = Math.min(position, text.length());
        String value = TypeUpdateText.fit(text.substring(0, at) + bad + text.substring(at), 50);
        TypeUpdateEdits.Edited e = TypeUpdateEdits.editAlphanumRequired(work("01", value), TypeUpdateMessages.TRANSACTION_DESC, value);
        assertThat(e.flag()).isEqualTo(TypeUpdateFlag.NOT_OK);
        assertThat(e.work().returnMessage()).startsWith("Transaction Desc can have numbers or alphabets only.");
    }

    @Provide
    Arbitrary<Character> otherCharacter() {
        return Arbitraries.chars().with("-.,*/#@!&'()_+=\u00e9\u0000");
    }

    @Provide
    Arbitrary<Integer> position() {
        return Arbitraries.integers().between(0, 49);
    }

    @Property
    @Label("BR-COTRTUPC-038: the first error of a key press stays on the error line, within 75 characters")
    void firstErrorWins(@ForAll("withLetter") String code, @ForAll("otherCharacter") char bad) {
        TypeUpdateWork w = work(code, "");
        TypeUpdateEdits.Edited first = TypeUpdateEdits.editNumericRequired(w, TypeUpdateMessages.TRAN_TYPE_CODE, code);
        String desc = TypeUpdateText.fit("A" + bad, 50);
        TypeUpdateEdits.Edited second = TypeUpdateEdits.editAlphanumRequired(first.work(), TypeUpdateMessages.TRANSACTION_DESC, desc);
        assertThat(second.flag()).isEqualTo(TypeUpdateFlag.NOT_OK);
        assertThat(second.work().returnMessage()).isEqualTo(first.work().returnMessage()).hasSize(TypeUpdateMessages.RETURN_WIDTH);
    }

    @Provide
    Arbitrary<String> infoText() {
        return Arbitraries.strings().withChars("abcXYZ .?").ofMinLength(1).ofMaxLength(40)
                .filter(s -> !s.startsWith(" ") && !s.endsWith(" "));
    }

    @Property
    @Label("BR-COTRTUPC-038: the information text starts at (40 - length) / 2 + 1 of a 40-character area")
    void informationTextIsCentred(@ForAll("infoText") String text) {
        String out = TypeUpdateScreenBuilder.center(TypeUpdateText.fit(text, 40));
        assertThat(out).hasSize(40);
        int start = (40 - text.length()) / 2;
        assertThat(out.substring(start, start + text.length())).isEqualTo(text);
        assertThat(out.substring(0, start)).isBlank();
        assertThat(out.substring(start + text.length())).isBlank();
    }

    @Property
    @Label("BR-COTRTUPC-020: descriptions differing only in letter case and surrounding spaces are no change")
    void caseAndSpacesAreNoChange(@ForAll("alphanumericText") String text, @ForAll("position") int lead) {
        String core = TypeUpdateText.trim(text.length() > 45 ? text.substring(0, 45) : text);
        Assume.that(!core.isEmpty());
        String old = TypeUpdateText.fit(core, 50);
        String typed = TypeUpdateText.fit(" ".repeat(lead % 5) + core.toUpperCase(Locale.ROOT), 50);
        TypeUpdateWork w = TypeUpdateWork.start(CardDemoCommarea.initial(),
                TypeUpdateCommarea.initial().withOld("01", old).withNew("01", TypeUpdateText.fit(TypeUpdateText.trim(typed), 50)),
                TypeUpdateKey.ENTER);
        TypeUpdateWork compared = TypeUpdateEdits.compareOldNew(w);
        assertThat(compared.noChangesFound()).isTrue();
        assertThat(compared.returnMessage()).startsWith("No change detected with respect to values fetched.");
    }
}
