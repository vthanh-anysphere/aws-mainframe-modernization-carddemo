package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.EditedPicture;
import com.example.carddemo.platform.cobol.Intrinsics;
import com.example.carddemo.platform.cobol.PicNumber;

/**
 * The input edits of COTRTUPC as pure functions over the values the paragraphs share. Each edit returns the
 * WS-EDIT-ALPHANUM-ONLY-FLAGS byte, whether it set INPUT-ERROR, and WS-RETURN-MSG, which an edit fills only while
 * no earlier message is set.
 */
public final class InputEdits {

    /** Result of 1230-EDIT-ALPHANUM-REQD or 1245-EDIT-NUM-REQD. */
    public record Edit(char flag, boolean inputError, ReturnMessage message) {
    }

    /** Result of 1210-EDIT-TRANTYPE: the edit and TTUP-NEW-TTYP-TYPE after normalisation. */
    public record TypeEdit(Edit edit, String type) {
    }

    /** Result of 1205-COMPARE-OLD-NEW: WS-DATACHANGED-FLAG and WS-RETURN-MSG. */
    public record Comparison(char dataChanged, ReturnMessage message) {
    }

    static final String TYPE_NAME = "Tran Type code";
    static final String DESCRIPTION_NAME = "Transaction Desc";
    /** WS-EDIT-NUMERIC-2 PIC 9(02) and its MOVE to WS-EDIT-ALPHANUMERIC-2 PIC X(02). */
    private static final PicNumber NUMERIC_2 = PicNumber.of("9(2)");
    private static final EditedPicture ALPHANUMERIC_2 = EditedPicture.of("99");

    /** Result of 1200-EDIT-MAP-INPUTS: the program state, the flags and the error line after the edits. */
    public record Edited(ProgramState state, EditFlags flags, ReturnMessage message) {
    }

    private InputEdits() {
    }

    /**
     * 1200-EDIT-MAP-INPUTS (COTRTUPC.cbl:689-777). A rejected code ends in "no details fetched": the state 'K' set
     * at line 729 is overwritten at line 730 (BR-COTRTUPC-014). Unchanged values leave the state as it was.
     */
    @BusinessRule({"BR-COTRTUPC-010", "BR-COTRTUPC-014", "BR-COTRTUPC-018", "BR-COTRTUPC-019", "BR-COTRTUPC-021",
        "BR-COTRTUPC-022", "BR-COTRTUPC-025"})
    public static Edited editMapInputs(ProgramState received, EditFlags initial, ReturnMessage initialMessage, CcardAid aid,
                                       String typeInput) {
        ProgramState state = received;
        EditFlags flags = initial.inputOk();
        ReturnMessage message = initialMessage;
        if (state.action().detailsNotFound()
                && Alphanumeric.equalPadded(Intrinsics.trim(typeInput), state.newDetails().type())) {
            if (aid != CcardAid.PFK05) {
                state = state.withAction(ChangeAction.DETAILS_NOT_FETCHED);
            }
            return new Edited(state, flags.withTranFilter(EditFlags.LOW_VALUE), message);
        }
        if (!(state.action().createNewRecord() || state.action().changesOkNotConfirmed())) {
            TypeEdit typeEdit = editTranType(state.newDetails().type(), message);
            flags = flags.withTranFilter(typeEdit.edit().flag());
            if (typeEdit.edit().inputError()) {
                flags = flags.inputError();
            }
            message = typeEdit.edit().message();
            state = state.withNewDetails(state.newDetails().withType(typeEdit.type()));
            if (flags.tranFilterBlank()) {
                if (message.isOff()) {
                    message = ReturnMessage.of(ReturnMessage.NO_SEARCH_CRITERIA_RECEIVED);
                }
                return new Edited(state.withAction(ChangeAction.DETAILS_NOT_FETCHED), flags, message);
            }
            if (flags.tranFilterNotOk()) {
                return new Edited(state.withAction(ChangeAction.INVALID_SEARCH_KEYS).withAction(ChangeAction.DETAILS_NOT_FETCHED),
                        flags, message);
            }
            if (state.action().detailsNotFetched()) {
                return new Edited(state, flags, message);
            }
        }
        flags = flags.withTranFilter(EditFlags.LOW_VALUE);
        Comparison comparison = compareOldNew(state, message);
        flags = flags.withDataChanged(comparison.dataChanged());
        message = comparison.message();
        if (flags.noChangesFound() || state.action().changesOkNotConfirmed() || state.action().changesOkayedAndDone()) {
            return new Edited(state, flags.withDescription(EditFlags.LOW_VALUE), message);
        }
        state = state.withAction(ChangeAction.CHANGES_NOT_OK);
        Edit description = editAlphanumericRequired(DESCRIPTION_NAME, state.newDetails().description(), message);
        flags = flags.withDescription(description.flag());
        if (description.inputError()) {
            flags = flags.inputError();
        }
        message = description.message();
        if (!flags.isInputError()) {
            state = state.withAction(ChangeAction.CHANGES_OK_NOT_CONFIRMED);
        }
        return new Edited(state, flags, message);
    }

    /**
     * 1150-STORE-MAP-IN-NEW (COTRTUPC.cbl:652-688). On the not-found screen, Enter with the code already looked up
     * keeps the captured values. Otherwise both fields are captured: a single '*' or spaces is LOW-VALUES, anything
     * else is trimmed and left-aligned.
     */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-018"})
    public static ProgramState storeMapInNew(ProgramState state, CcardAid aid, String typeInput, String descriptionInput) {
        if (state.action().detailsNotFound() && aid != CcardAid.PFK05
                && Alphanumeric.equalPadded(Intrinsics.trim(typeInput), state.newDetails().type())) {
            return state;
        }
        TypeDetails captured = TypeDetails.initialized();
        captured = Alphanumeric.isStarOrSpaces(typeInput)
                ? captured.withType(Alphanumeric.lowValues(TypeDetails.TYPE_LENGTH))
                : captured.withType(Alphanumeric.moveTrimmed(typeInput, TypeDetails.TYPE_LENGTH));
        captured = Alphanumeric.isStarOrSpaces(descriptionInput)
                ? captured.withDescription(Alphanumeric.lowValues(TypeDetails.DESCRIPTION_LENGTH))
                : captured.withDescription(Alphanumeric.moveTrimmed(descriptionInput, TypeDetails.DESCRIPTION_LENGTH));
        return state.withNewDetails(captured);
    }

    /**
     * 1210-EDIT-TRANTYPE (COTRTUPC.cbl:820-843): the code must be supplied, numeric and not zero; a valid code is
     * replaced by its value in two digits. The unsigned PIC 9(02) drops the sign and the fraction without ROUNDED.
     */
    @BusinessRule({"BR-COTRTUPC-010", "BR-COTRTUPC-011", "BR-COTRTUPC-012", "BR-COTRTUPC-013"})
    public static TypeEdit editTranType(String type, ReturnMessage message) {
        Edit edit = editNumericRequired(TYPE_NAME, type, message);
        if (edit.flag() != EditFlags.LOW_VALUE) {
            return new TypeEdit(edit, type);
        }
        String normalised = ALPHANUMERIC_2.format(NUMERIC_2.store(Intrinsics.numval(type), CobolRounding.TRUNCATION).amount())
                .replace(' ', '0');
        return new TypeEdit(edit, normalised);
    }

    /** 1245-EDIT-NUM-REQD (COTRTUPC.cbl:907-976). */
    @BusinessRule({"BR-COTRTUPC-010", "BR-COTRTUPC-011", "BR-COTRTUPC-012"})
    public static Edit editNumericRequired(String variableName, String value, ReturnMessage message) {
        if (isNotSupplied(value)) {
            return new Edit(EditFlags.BLANK, true, ifOff(message, variableName, " must be supplied."));
        }
        if (Intrinsics.testNumval(value) != 0) {
            return new Edit(EditFlags.NOT_OK, true, ifOff(message, variableName, " must be numeric."));
        }
        if (Intrinsics.numval(value).signum() == 0) {
            return new Edit(EditFlags.NOT_OK, true, ifOff(message, variableName, " must not be zero."));
        }
        return new Edit(EditFlags.LOW_VALUE, false, message);
    }

    /**
     * 1230-EDIT-ALPHANUM-REQD (COTRTUPC.cbl:849-905): required, and only A-Z, a-z, 0-9 and spaces. The INSPECT
     * CONVERTING turns every allowed character into a space, so anything left after TRIM is not allowed.
     */
    @BusinessRule({"BR-COTRTUPC-022", "BR-COTRTUPC-023"})
    public static Edit editAlphanumericRequired(String variableName, String value, ReturnMessage message) {
        if (isNotSupplied(value)) {
            return new Edit(EditFlags.BLANK, true, ifOff(message, variableName, " must be supplied."));
        }
        StringBuilder converted = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
            converted.append(allowed ? ' ' : c);
        }
        if (!Intrinsics.trim(converted.toString()).isEmpty()) {
            return new Edit(EditFlags.NOT_OK, true, ifOff(message, variableName, " can have numbers or alphabets only."));
        }
        return new Edit(EditFlags.LOW_VALUE, false, message);
    }

    /**
     * 1205-COMPARE-OLD-NEW (COTRTUPC.cbl:783-812): code and trimmed description compared ignoring case. A change is
     * flagged only while no message is set; with a message set the flag stays "no changes found".
     */
    @BusinessRule("BR-COTRTUPC-021")
    public static Comparison compareOldNew(ProgramState state, ReturnMessage message) {
        TypeDetails entered = state.newDetails();
        TypeDetails fetched = state.oldDetails();
        String enteredDescription = Intrinsics.trim(entered.description());
        String fetchedDescription = Intrinsics.trim(fetched.description());
        boolean same = Intrinsics.upperCase(entered.type()).equals(Intrinsics.upperCase(fetched.type()))
                && Alphanumeric.equalPadded(Intrinsics.upperCase(enteredDescription), Intrinsics.upperCase(fetchedDescription))
                && enteredDescription.length() == fetchedDescription.length();
        if (same) {
            return new Comparison('0', message.isOff() ? ReturnMessage.of(ReturnMessage.NO_CHANGES_DETECTED) : message);
        }
        return new Comparison(message.isOff() ? '1' : '0', message);
    }

    private static boolean isNotSupplied(String value) {
        return Alphanumeric.isLowValues(value) || Alphanumeric.isSpaces(value) || Intrinsics.trim(value).isEmpty();
    }

    private static ReturnMessage ifOff(ReturnMessage message, String variableName, String suffix) {
        return message.isOff() ? message.string(Intrinsics.trim(variableName), suffix) : message;
    }
}
