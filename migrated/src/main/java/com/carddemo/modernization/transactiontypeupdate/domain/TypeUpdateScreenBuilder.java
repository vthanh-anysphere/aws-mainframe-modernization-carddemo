package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.PicNumber;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.shared.domain.ScreenDateTime;
import com.carddemo.modernization.shared.domain.ScreenText;
import java.math.BigDecimal;

/**
 * 3000-SEND-MAP (COTRTUPC.cbl:1089-1443): the screen for the state the key press ended in. The paragraphs run in
 * the legacy order because 3200 changes what 3300 tests (it clears the new values and the description flag).
 */
public final class TypeUpdateScreenBuilder {

    /** WS-STRING-MID PIC 9(3). */
    private static final PicNumber STRING_MID = PicNumber.unsigned(3, 0);

    /** The map sent and the working values after the paragraphs that changed them. */
    public record Sent(TypeUpdateScreen screen, TypeUpdateWork work) {
    }

    private record Values(TypeUpdateWork work, String typeCode, String description) {
    }

    private record Attributes(TypeUpdateAttribute typeCode, TypeUpdateAttribute description) {
    }

    private TypeUpdateScreenBuilder() {
    }

    @BusinessRule({"BR-COTRTUPC-037", "BR-COTRTUPC-038"})
    public static Sent send(TypeUpdateWork input, ScreenDateTime now) {
        Values values = screenValues(input);
        TypeUpdateWork w = values.work();
        String info = TypeUpdateText.fit(center(infoMessage(w)), TypeUpdateScreen.INFO_WIDTH);
        String error = TypeUpdateText.fit(w.returnMessage(), TypeUpdateScreen.ERROR_WIDTH);
        Attributes attributes = attributes(w);
        TypeUpdateField cursor = cursor(w);
        boolean reenter = w.common().pgmContext() == CardDemoCommarea.PGM_REENTER;

        String typeCode = values.typeCode();
        TypeUpdateColor typeColor = TypeUpdateColor.MAP_DEFAULT;
        if (w.typeFlag() == TypeUpdateFlag.NOT_OK || w.isState(TypeUpdateState.DELETE_FAILED)) {
            typeColor = TypeUpdateColor.RED;
        }
        if (w.typeFlag() == TypeUpdateFlag.BLANK && reenter) {
            typeCode = TypeUpdateText.fit("*", TypeUpdateScreen.TYPE_WIDTH);
            typeColor = TypeUpdateColor.RED;
        }
        String description = values.description();
        TypeUpdateColor descriptionColor = TypeUpdateColor.MAP_DEFAULT;
        if (!searchKeyScreen(w)) {
            TypeUpdateFlag d = w.descriptionFlag();
            if ((d == TypeUpdateFlag.NOT_OK || d == TypeUpdateFlag.BLANK) && reenter) {
                descriptionColor = TypeUpdateColor.RED;
                if (d == TypeUpdateFlag.BLANK) {
                    description = TypeUpdateText.fit("*", TypeUpdateScreen.DESCRIPTION_WIDTH);
                }
            }
        }

        TypeUpdateAttribute infoAttribute = TypeUpdateText.isLowValuesOrSpaces(infoMessage(w))
                ? TypeUpdateAttribute.DARK : TypeUpdateAttribute.AUTOSKIP_BRIGHT;
        ScreenKeys keys = keys(w.program());
        TypeUpdateScreen screen = new TypeUpdateScreen(ScreenText.TITLE01, ScreenText.TITLE02, TypeUpdateMessages.THIS_TRANID,
                TypeUpdateMessages.THIS_PROGRAM, now.mmDdYy(), now.hhMmSs(), typeCode, attributes.typeCode(), typeColor,
                description, attributes.description(), descriptionColor, info, infoAttribute, error,
                keys.enterExit(), keys.delete(), keys.save(), keys.cancel(), cursor);
        return new Sent(screen, w);
    }

    /** 3200-SETUP-SCREEN-VARS with 3201/3202/3203 (COTRTUPC.cbl:1140-1205). */
    @BusinessRule({"BR-COTRTUPC-002", "BR-COTRTUPC-012", "BR-COTRTUPC-014", "BR-COTRTUPC-017"})
    private static Values screenValues(TypeUpdateWork w) {
        String low2 = TypeUpdateText.lowValues(TypeUpdateScreen.TYPE_WIDTH);
        String low50 = TypeUpdateText.lowValues(TypeUpdateScreen.DESCRIPTION_WIDTH);
        if (w.common().pgmContext() == CardDemoCommarea.PGM_ENTER) {
            return new Values(w, low2, low50);
        }
        TypeUpdateCommarea p = w.program();
        if (p.is(TypeUpdateState.NOT_FETCHED)) {
            return new Values(w, low2, low50);
        }
        boolean showsNew = p.is(TypeUpdateState.CHANGES_NOT_OK) || p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)
                || p.is(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR) || p.is(TypeUpdateState.CHANGES_OKAYED_BUT_FAILED)
                || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || p.is(TypeUpdateState.INVALID_SEARCH_KEYS)
                || p.is(TypeUpdateState.CREATE_NEW_RECORD) || p.is(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
        if (showsNew) {
            return new Values(w, p.newType(), p.newDescription());
        }
        TypeUpdateCommarea cleared = p.withNew(TypeUpdateText.spaces(TypeUpdateCommarea.TYPE_WIDTH),
                TypeUpdateText.spaces(TypeUpdateCommarea.DESCRIPTION_WIDTH));
        return new Values(w.withProgram(cleared).withDescriptionFlag(TypeUpdateFlag.VALID), p.oldType(), p.oldDescription());
    }

    /** 3250-SETUP-INFOMSG (COTRTUPC.cbl:1210-1247): WS-INFO-MSG X(40) for the state. */
    @BusinessRule({"BR-COTRTUPC-013", "BR-COTRTUPC-014", "BR-COTRTUPC-017", "BR-COTRTUPC-021", "BR-COTRTUPC-022",
            "BR-COTRTUPC-025", "BR-COTRTUPC-028", "BR-COTRTUPC-030", "BR-COTRTUPC-031", "BR-COTRTUPC-032", "BR-COTRTUPC-033"})
    static String infoMessage(TypeUpdateWork w) {
        TypeUpdateCommarea p = w.program();
        if (w.common().pgmContext() == CardDemoCommarea.PGM_ENTER
                || p.is(TypeUpdateState.NOT_FETCHED) || p.is(TypeUpdateState.INVALID_SEARCH_KEYS)) {
            return TypeUpdateMessages.PROMPT_FOR_SEARCH_KEYS;
        }
        if (p.is(TypeUpdateState.DETAILS_NOT_FOUND)) {
            return TypeUpdateMessages.PROMPT_CREATE_NEW_RECORD;
        }
        if (p.is(TypeUpdateState.SHOW_DETAILS) || (p.is(TypeUpdateState.CHANGES_BACKED_OUT) && p.oldTypeEmpty())) {
            return TypeUpdateMessages.PROMPT_FOR_SEARCH_KEYS;
        }
        if (p.is(TypeUpdateState.CHANGES_BACKED_OUT) || p.is(TypeUpdateState.CHANGES_NOT_OK)) {
            return TypeUpdateMessages.PROMPT_FOR_CHANGES;
        }
        if (p.is(TypeUpdateState.CONFIRM_DELETE)) {
            return TypeUpdateMessages.PROMPT_DELETE_CONFIRM;
        }
        if (p.is(TypeUpdateState.DELETE_FAILED)) {
            return TypeUpdateMessages.INFORM_FAILURE;
        }
        if (p.is(TypeUpdateState.DELETE_DONE)) {
            return TypeUpdateMessages.CONFIRM_DELETE_SUCCESS;
        }
        if (p.is(TypeUpdateState.CREATE_NEW_RECORD)) {
            return TypeUpdateMessages.PROMPT_FOR_NEWDATA;
        }
        if (p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)) {
            return TypeUpdateMessages.PROMPT_FOR_CONFIRMATION;
        }
        if (p.is(TypeUpdateState.CHANGES_OKAYED_AND_DONE)) {
            return TypeUpdateMessages.CONFIRM_UPDATE_SUCCESS;
        }
        if (p.is(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR) || p.is(TypeUpdateState.CHANGES_OKAYED_BUT_FAILED)) {
            return TypeUpdateMessages.INFORM_FAILURE;
        }
        // WHEN WS-NO-INFO-MESSAGE: WS-INFO-MSG is always spaces here (only 9000-READ-TRANTYPE sets it, to spaces).
        return TypeUpdateMessages.PROMPT_FOR_SEARCH_KEYS;
    }

    /**
     * The centring of 3250 (COTRTUPC.cbl:1251-1262): the trimmed text starts at (40 - length) / 2 + 1, the division
     * truncated into WS-STRING-MID PIC 9(3), in the 40-character WS-STRING-OUT.
     */
    @BusinessRule("BR-COTRTUPC-038")
    public static String center(String info40) {
        int length = TypeUpdateText.trim(info40).length();
        int mid = STRING_MID.quotient(BigDecimal.valueOf(TypeUpdateMessages.INFO_WIDTH - length), BigDecimal.valueOf(2),
                CobolRounding.TRUNCATION).amount().intValueExact() + 1;
        String out = TypeUpdateText.spaces(TypeUpdateMessages.INFO_WIDTH);
        return out.substring(0, mid - 1) + info40.substring(0, length) + out.substring(mid - 1 + length);
    }

    /** 3300-SETUP-SCREEN-ATTRS with 3310/3320 (COTRTUPC.cbl:1269-1298, 1368-1381). */
    @BusinessRule({"BR-COTRTUPC-046", "BR-COTRTUPC-012", "BR-COTRTUPC-025"})
    private static Attributes attributes(TypeUpdateWork w) {
        TypeUpdateCommarea p = w.program();
        if (p.is(TypeUpdateState.NOT_FETCHED) || p.is(TypeUpdateState.INVALID_SEARCH_KEYS) || p.is(TypeUpdateState.DETAILS_NOT_FOUND)
                || (p.is(TypeUpdateState.CHANGES_BACKED_OUT) && p.oldTypeEmpty())) {
            return new Attributes(TypeUpdateAttribute.UNPROTECTED_FSET, TypeUpdateAttribute.PROTECTED_FSET);
        }
        if (p.is(TypeUpdateState.SHOW_DETAILS) || p.is(TypeUpdateState.CHANGES_NOT_OK) || p.is(TypeUpdateState.CREATE_NEW_RECORD)
                || p.is(TypeUpdateState.CHANGES_BACKED_OUT)) {
            return new Attributes(TypeUpdateAttribute.PROTECTED_FSET, TypeUpdateAttribute.UNPROTECTED_FSET);
        }
        if (p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED) || p.is(TypeUpdateState.CHANGES_OKAYED_AND_DONE)
                || p.is(TypeUpdateState.CONFIRM_DELETE) || p.is(TypeUpdateState.START_DELETE)
                || p.is(TypeUpdateState.DELETE_DONE) || p.is(TypeUpdateState.DELETE_FAILED)) {
            return new Attributes(TypeUpdateAttribute.PROTECTED_FSET, TypeUpdateAttribute.PROTECTED_FSET);
        }
        return new Attributes(TypeUpdateAttribute.UNPROTECTED_FSET, TypeUpdateAttribute.PROTECTED_FSET);
    }

    /** The cursor EVALUATE of 3300 (COTRTUPC.cbl:1303-1325). */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-019", "BR-COTRTUPC-022"})
    private static TypeUpdateField cursor(TypeUpdateWork w) {
        TypeUpdateCommarea p = w.program();
        if (p.is(TypeUpdateState.NOT_FETCHED) || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || p.is(TypeUpdateState.INVALID_SEARCH_KEYS)
                || w.typeFlag() == TypeUpdateFlag.NOT_OK || w.typeFlag() == TypeUpdateFlag.BLANK
                || p.is(TypeUpdateState.CHANGES_OKAYED_AND_DONE) || (p.is(TypeUpdateState.CHANGES_BACKED_OUT) && p.oldTypeEmpty())) {
            return TypeUpdateField.TYPE_CODE;
        }
        if (p.is(TypeUpdateState.CREATE_NEW_RECORD) || w.messageIs(TypeUpdateMessages.NO_CHANGES_DETECTED)
                || w.descriptionFlag() == TypeUpdateFlag.NOT_OK || w.descriptionFlag() == TypeUpdateFlag.BLANK
                || isChangesMade(p) || p.is(TypeUpdateState.CHANGES_BACKED_OUT) || p.is(TypeUpdateState.SHOW_DETAILS)) {
            return TypeUpdateField.DESCRIPTION;
        }
        return TypeUpdateField.TYPE_CODE;
    }

    /** The early exit of 3300 before the description colour (COTRTUPC.cbl:1342-1350). */
    private static boolean searchKeyScreen(TypeUpdateWork w) {
        TypeUpdateCommarea p = w.program();
        return p.is(TypeUpdateState.NOT_FETCHED) || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || p.is(TypeUpdateState.INVALID_SEARCH_KEYS)
                || w.typeFlag() == TypeUpdateFlag.BLANK || w.typeFlag() == TypeUpdateFlag.NOT_OK;
    }

    private record ScreenKeys(TypeUpdateAttribute enterExit, TypeUpdateAttribute delete, TypeUpdateAttribute save,
            TypeUpdateAttribute cancel) {
    }

    /** 3391-SETUP-PFKEY-ATTRS (COTRTUPC.cbl:1397-1423); F6=Add is never brightened. */
    @BusinessRule({"BR-COTRTUPC-006", "BR-COTRTUPC-030"})
    private static ScreenKeys keys(TypeUpdateCommarea p) {
        TypeUpdateAttribute bright = TypeUpdateAttribute.AUTOSKIP_BRIGHT;
        TypeUpdateAttribute none = TypeUpdateAttribute.MAP_DEFAULT;
        TypeUpdateAttribute enterExit = p.is(TypeUpdateState.CONFIRM_DELETE) ? TypeUpdateAttribute.DARK : bright;
        TypeUpdateAttribute delete = p.is(TypeUpdateState.SHOW_DETAILS) || p.is(TypeUpdateState.CONFIRM_DELETE) ? bright : none;
        TypeUpdateAttribute save = p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED) || p.is(TypeUpdateState.DETAILS_NOT_FOUND) ? bright : none;
        TypeUpdateAttribute cancel = p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED) || p.is(TypeUpdateState.SHOW_DETAILS)
                || p.is(TypeUpdateState.DETAILS_NOT_FOUND) || p.is(TypeUpdateState.CONFIRM_DELETE)
                || p.is(TypeUpdateState.CREATE_NEW_RECORD) ? bright : none;
        return new ScreenKeys(enterExit, delete, save, cancel);
    }

    private static boolean isChangesMade(TypeUpdateCommarea p) {
        return p.is(TypeUpdateState.CHANGES_NOT_OK) || p.is(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)
                || p.is(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR) || p.is(TypeUpdateState.CHANGES_OKAYED_BUT_FAILED);
    }
}
