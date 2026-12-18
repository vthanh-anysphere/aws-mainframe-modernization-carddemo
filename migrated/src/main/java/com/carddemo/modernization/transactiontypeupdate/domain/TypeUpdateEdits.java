package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.PicNumber;
import java.math.BigInteger;

/**
 * 1150-STORE-MAP-IN-NEW and 1200-EDIT-MAP-INPUTS with the edit paragraphs they perform (COTRTUPC.cbl:652-973), in
 * the legacy order. Each step takes the key press's working values and returns new ones.
 */
public final class TypeUpdateEdits {

    /** WS-EDIT-NUMERIC-2 PIC 9(02). */
    private static final PicNumber EDIT_NUMERIC_2 = PicNumber.unsigned(2, 0);
    /** LIT-ALL-ALPHANUM-FROM-X (COTRTUPC.cbl:230-237): the characters INSPECT CONVERTING turns into spaces. */
    private static final String ALPHANUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    /** The working values after one field edit and the edit's WS-EDIT-ALPHANUM-ONLY-FLAGS result. */
    public record Edited(TypeUpdateWork work, TypeUpdateFlag flag) {
    }

    private TypeUpdateEdits() {
    }

    /**
     * 1150-STORE-MAP-IN-NEW (COTRTUPC.cbl:652-685). The screen fields are TRTYPCDI X(2) and TRTYDSCI X(50) as RECEIVE
     * MAP left them. On the not-found screen, a code equal to the remembered one keeps the remembered values.
     */
    @BusinessRule({"BR-COTRTUPC-012", "BR-COTRTUPC-016", "BR-COTRTUPC-042"})
    public static TypeUpdateWork storeMapInNew(TypeUpdateWork w, String typeField, String descriptionField) {
        TypeUpdateCommarea p = w.program();
        if (p.is(TypeUpdateState.DETAILS_NOT_FOUND) && w.aid() != TypeUpdateKey.PF5
                && TypeUpdateText.equalsPadded(TypeUpdateText.trim(typeField), p.newType())) {
            return w;
        }
        String type = notEntered(typeField) ? TypeUpdateText.lowValues(TypeUpdateCommarea.TYPE_WIDTH)
                : TypeUpdateText.fit(TypeUpdateText.trim(typeField), TypeUpdateCommarea.TYPE_WIDTH);
        String description = notEntered(descriptionField) ? TypeUpdateText.lowValues(TypeUpdateCommarea.DESCRIPTION_WIDTH)
                : TypeUpdateText.fit(TypeUpdateText.trim(descriptionField), TypeUpdateCommarea.DESCRIPTION_WIDTH);
        return w.withProgram(p.withNew(type, description));
    }

    /** {@code field = '*' OR field = SPACES}. */
    private static boolean notEntered(String field) {
        return TypeUpdateText.equalsPadded(field, "*") || TypeUpdateText.isAll(field, ' ');
    }

    /** 1200-EDIT-MAP-INPUTS (COTRTUPC.cbl:689-777). */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-016", "BR-COTRTUPC-018", "BR-COTRTUPC-021", "BR-COTRTUPC-039"})
    public static TypeUpdateWork editMapInputs(TypeUpdateWork input, String typeField) {
        TypeUpdateWork w = input.withInputError(false);
        if (w.isState(TypeUpdateState.DETAILS_NOT_FOUND)
                && TypeUpdateText.equalsPadded(TypeUpdateText.trim(typeField), w.program().newType())) {
            if (w.aid() != TypeUpdateKey.PF5) {
                w = w.withState(TypeUpdateState.NOT_FETCHED);
            }
            return w.withTypeFlag(TypeUpdateFlag.VALID);
        }
        if (!(w.isState(TypeUpdateState.CREATE_NEW_RECORD) || w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED))) {
            w = editTrantype(w);
            if (w.typeFlag() == TypeUpdateFlag.BLANK) {
                return w.withFirstMessage(TypeUpdateMessages.NO_SEARCH_CRITERIA_RECEIVED).withState(TypeUpdateState.NOT_FETCHED);
            }
            if (w.typeFlag() == TypeUpdateFlag.NOT_OK) {
                return w.withState(TypeUpdateState.INVALID_SEARCH_KEYS).withState(TypeUpdateState.NOT_FETCHED);
            }
            if (w.isState(TypeUpdateState.NOT_FETCHED)) {
                return w;
            }
        }
        w = w.withTypeFlag(TypeUpdateFlag.VALID);
        w = compareOldNew(w);
        if (w.noChangesFound() || w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)
                || w.isState(TypeUpdateState.CHANGES_OKAYED_AND_DONE)) {
            return w.withDescriptionFlag(TypeUpdateFlag.VALID);
        }
        w = w.withState(TypeUpdateState.CHANGES_NOT_OK);
        Edited desc = editAlphanumRequired(w, TypeUpdateMessages.TRANSACTION_DESC, w.program().newDescription());
        w = desc.work().withDescriptionFlag(desc.flag());
        return w.inputError() ? w : w.withState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
    }

    /** 1205-COMPARE-OLD-NEW (COTRTUPC.cbl:783-812): equal ignoring case, surrounding spaces and with equal trimmed length. */
    @BusinessRule("BR-COTRTUPC-020")
    public static TypeUpdateWork compareOldNew(TypeUpdateWork input) {
        TypeUpdateWork w = input.withChanged(TypeUpdateChange.NO_CHANGES_FOUND);
        TypeUpdateCommarea p = w.program();
        String newDesc = TypeUpdateText.trim(p.newDescription());
        String oldDesc = TypeUpdateText.trim(p.oldDescription());
        boolean same = TypeUpdateText.equalsPadded(TypeUpdateText.upper(p.newType()), TypeUpdateText.upper(p.oldType()))
                && TypeUpdateText.equalsPadded(TypeUpdateText.upper(newDesc), TypeUpdateText.upper(oldDesc))
                && newDesc.length() == oldDesc.length();
        if (same) {
            return w.withFirstMessage(TypeUpdateMessages.NO_CHANGES_DETECTED);
        }
        return w.messageOff() ? w.withChanged(TypeUpdateChange.CHANGE_HAS_OCCURRED) : w;
    }

    /**
     * 1210-EDIT-TRANTYPE (COTRTUPC.cbl:820-843): the code must be supplied, numeric and not zero; a valid code is
     * stored as NUMVAL moved to PIC 9(02) (unsigned, fraction truncated), so '-5', '5.' and '+5' become '05' and '.5'
     * becomes '00'.
     */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-010", "BR-COTRTUPC-042"})
    public static TypeUpdateWork editTrantype(TypeUpdateWork input) {
        TypeUpdateWork w = input.withTypeFlag(TypeUpdateFlag.NOT_OK);
        Edited code = editNumericRequired(w, TypeUpdateMessages.TRAN_TYPE_CODE, w.program().newType());
        w = code.work().withTypeFlag(code.flag());
        if (w.typeFlag() == TypeUpdateFlag.VALID) {
            BigInteger n = EDIT_NUMERIC_2.store(TypeUpdateNumval.value(w.program().newType()), CobolRounding.TRUNCATION)
                    .amount().toBigInteger();
            String two = n.compareTo(BigInteger.TEN) < 0 ? "0" + n : n.toString();
            w = w.withProgram(w.program().withNew(two, w.program().newDescription()));
        }
        return w;
    }

    /** 1245-EDIT-NUM-REQD (COTRTUPC.cbl:907-973) on a 2-character value. */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-010"})
    public static Edited editNumericRequired(TypeUpdateWork w, String name, String value) {
        if (blank(value)) {
            return new Edited(error(w, name, " must be supplied."), TypeUpdateFlag.BLANK);
        }
        if (!TypeUpdateNumval.isValid(value)) {
            return new Edited(error(w, name, " must be numeric."), TypeUpdateFlag.NOT_OK);
        }
        if (TypeUpdateNumval.value(value).signum() == 0) {
            return new Edited(error(w, name, " must not be zero."), TypeUpdateFlag.NOT_OK);
        }
        return new Edited(w, TypeUpdateFlag.VALID);
    }

    /**
     * 1230-EDIT-ALPHANUM-REQD (COTRTUPC.cbl:849-905) on the 50-character description: required, and only A-Z, a-z,
     * 0-9 and spaces (INSPECT CONVERTING them to spaces must leave nothing).
     */
    @BusinessRule({"BR-COTRTUPC-019", "BR-COTRTUPC-042"})
    public static Edited editAlphanumRequired(TypeUpdateWork w, String name, String value) {
        if (blank(value)) {
            return new Edited(error(w, name, " must be supplied."), TypeUpdateFlag.BLANK);
        }
        StringBuilder converted = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            converted.append(ALPHANUM.indexOf(c) >= 0 ? ' ' : c);
        }
        if (!TypeUpdateText.trim(converted.toString()).isEmpty()) {
            return new Edited(error(w, name, " can have numbers or alphabets only."), TypeUpdateFlag.NOT_OK);
        }
        return new Edited(w, TypeUpdateFlag.VALID);
    }

    /** Not supplied: all LOW-VALUES, all SPACES, or nothing left after TRIM. */
    private static boolean blank(String value) {
        return TypeUpdateText.isAll(value, TypeUpdateText.LOW_VALUE) || TypeUpdateText.isAll(value, ' ')
                || TypeUpdateText.trim(value).isEmpty();
    }

    /** SET INPUT-ERROR, and STRING TRIM(name) text INTO WS-RETURN-MSG only while no message is set. */
    private static TypeUpdateWork error(TypeUpdateWork w, String name, String text) {
        TypeUpdateWork e = w.withInputError(true);
        return e.messageOff() ? e.withStringIntoMessage(TypeUpdateText.trim(name), text) : e;
    }
}
