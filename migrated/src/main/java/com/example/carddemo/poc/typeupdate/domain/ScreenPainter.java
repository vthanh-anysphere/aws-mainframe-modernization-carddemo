package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.EditedPicture;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Attribute;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Color;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Cursor;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.MapField;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 3000-SEND-MAP (COTRTUPC.cbl:1089-1104) up to the SEND: header, field values, information line, attributes, cursor
 * and function-key legend, in the paragraph order of the legacy program. Painting also changes state the next task
 * receives (3200 re-initialises the new values in some states) and the description flag the later paragraphs test.
 */
public final class ScreenPainter {

    /** The painted map and the program state and flags after painting. */
    public record Painted(ScreenOutput screen, ProgramState state, EditFlags flags) {
    }

    /** CCDA-TITLE01 and CCDA-TITLE02 (app/cpy/COTTL01Y.cpy:18-22). */
    static final String TITLE01 = "      AWS Mainframe Modernization       ";
    static final String TITLE02 = "              CardDemo                  ";
    static final String THIS_TRANID = "CTTU";
    static final String THIS_PROGRAM = "COTRTUPC";
    private static final EditedPicture TWO_DIGITS = EditedPicture.of("99");

    private ScreenPainter() {
    }

    public static Painted paint(CardDemoArea area, ProgramState state, EditFlags flags, ReturnMessage message, LocalDateTime now) {
        Values values = setupScreenVars(area, state, flags);
        InfoMessage info = setupInfoMessage(area, values.state(), InfoMessage.none());
        Attributes attributes = setupScreenAttributes(area, values, message);
        MapField infomsg = new MapField(Alphanumeric.move(info.centred(), ScreenOutput.INFOMSG_LENGTH),
                info.isNone() ? Attribute.DFHBMDAR : Attribute.DFHBMASB, Color.MAP_DEFAULT);
        ChangeAction action = values.state().action();
        ScreenOutput screen = new ScreenOutput(TITLE01, TITLE02, THIS_TRANID, THIS_PROGRAM, currentDate(now), currentTime(now),
                attributes.trtypcd(), attributes.trtydsc(), infomsg,
                Alphanumeric.move(message.text(), ScreenOutput.ERRMSG_LENGTH),
                fkeysAttribute(action), fkey04Attribute(action), fkey05Attribute(action), Attribute.MAP_DEFAULT,
                fkey12Attribute(action), attributes.cursor());
        return new Painted(screen, values.state(), values.flags());
    }

    private record Values(ProgramState state, EditFlags flags, String type, String description) {
    }

    private record Attributes(MapField trtypcd, MapField trtydsc, Cursor cursor) {
    }

    /** 3100-SCREEN-INIT: WS-CURDATE-MM-DD-YY from FUNCTION CURRENT-DATE (app/cpy/CSDAT01Y.cpy:30-35). */
    @BusinessRule("BR-COTRTUPC-043")
    static String currentDate(LocalDateTime now) {
        return twoDigits(now.getMonthValue()) + "/" + twoDigits(now.getDayOfMonth()) + "/" + twoDigits(now.getYear() % 100);
    }

    /** 3100-SCREEN-INIT: WS-CURTIME-HH-MM-SS (app/cpy/CSDAT01Y.cpy:36-41). */
    @BusinessRule("BR-COTRTUPC-043")
    static String currentTime(LocalDateTime now) {
        return twoDigits(now.getHour()) + ":" + twoDigits(now.getMinute()) + ":" + twoDigits(now.getSecond());
    }

    private static String twoDigits(int value) {
        return TWO_DIGITS.format(BigDecimal.valueOf(value));
    }

    /** 3200-SETUP-SCREEN-VARS (COTRTUPC.cbl:1140-1171): which values are shown, and what is re-initialised. */
    @BusinessRule({"BR-COTRTUPC-016", "BR-COTRTUPC-024", "BR-COTRTUPC-036"})
    private static Values setupScreenVars(CardDemoArea area, ProgramState state, EditFlags flags) {
        String lowType = Alphanumeric.lowValues(TypeDetails.TYPE_LENGTH);
        String lowDescription = Alphanumeric.lowValues(TypeDetails.DESCRIPTION_LENGTH);
        if (area.isPgmEnter()) {
            return new Values(state, flags, lowType, lowDescription);
        }
        ChangeAction a = state.action();
        if (a.detailsNotFetched()) {
            return new Values(state, flags, lowType, lowDescription);
        }
        boolean showNew = a.changesMade() || a.changesNotOk() || a.detailsNotFound() || a.invalidSearchKeys()
                || a.createNewRecord() || a.changesOkayedAndDone();
        if (showNew) {
            return new Values(state, flags, state.newDetails().type(), state.newDetails().description());
        }
        ProgramState reset = state.withNewDetails(TypeDetails.initialized());
        return new Values(reset, flags.withDescription(EditFlags.LOW_VALUE), state.oldDetails().type(), state.oldDetails().description());
    }

    /** 3250-SETUP-INFOMSG (COTRTUPC.cbl:1210-1247): the first matching condition wins. */
    @BusinessRule({"BR-COTRTUPC-016", "BR-COTRTUPC-017", "BR-COTRTUPC-025", "BR-COTRTUPC-035", "BR-COTRTUPC-042"})
    static InfoMessage setupInfoMessage(CardDemoArea area, ProgramState state, InfoMessage current) {
        ChangeAction a = state.action();
        boolean oldTypeBlank = state.oldDetails().typeIsLowValuesOrSpaces();
        String text;
        if (area.isPgmEnter() || a.detailsNotFetched() || a.invalidSearchKeys()) {
            text = InfoMessage.PROMPT_FOR_SEARCH_KEYS;
        } else if (a.detailsNotFound()) {
            text = InfoMessage.PROMPT_CREATE_NEW_RECORD;
        } else if (a.showDetails() || (a.changesBackedOut() && oldTypeBlank)) {
            text = InfoMessage.PROMPT_FOR_SEARCH_KEYS;
        } else if (a.changesBackedOut() || a.changesNotOk()) {
            text = InfoMessage.PROMPT_FOR_CHANGES;
        } else if (a.confirmDelete()) {
            text = InfoMessage.PROMPT_DELETE_CONFIRM;
        } else if (a.deleteFailed()) {
            text = InfoMessage.INFORM_FAILURE;
        } else if (a.deleteDone()) {
            text = InfoMessage.CONFIRM_DELETE_SUCCESS;
        } else if (a.createNewRecord()) {
            text = InfoMessage.PROMPT_FOR_NEWDATA;
        } else if (a.changesOkNotConfirmed()) {
            text = InfoMessage.PROMPT_FOR_CONFIRMATION;
        } else if (a.changesOkayedAndDone()) {
            text = InfoMessage.CONFIRM_UPDATE_SUCCESS;
        } else if (a.changesFailed()) {
            text = InfoMessage.INFORM_FAILURE;
        } else if (current.isNone()) {
            text = InfoMessage.PROMPT_FOR_SEARCH_KEYS;
        } else {
            return current;
        }
        return InfoMessage.of(text);
    }

    /** 3300-SETUP-SCREEN-ATTRS (COTRTUPC.cbl:1269-1363): protection, cursor and colour. */
    @BusinessRule({"BR-COTRTUPC-010", "BR-COTRTUPC-014", "BR-COTRTUPC-024", "BR-COTRTUPC-039", "BR-COTRTUPC-040"})
    private static Attributes setupScreenAttributes(CardDemoArea area, Values values, ReturnMessage message) {
        ProgramState state = values.state();
        EditFlags flags = values.flags();
        ChangeAction a = state.action();
        boolean backedOutNew = a.changesBackedOut() && state.oldDetails().typeIsLowValuesOrSpaces();

        Attribute typeAttribute = Attribute.DFHBMPRF;
        Attribute descriptionAttribute = Attribute.DFHBMPRF;
        if (a.detailsNotFetched() || a.invalidSearchKeys() || a.detailsNotFound() || backedOutNew) {
            typeAttribute = Attribute.DFHBMFSE;
        } else if (a.showDetails() || a.changesNotOk() || a.createNewRecord() || a.changesBackedOut()) {
            descriptionAttribute = Attribute.DFHBMFSE;
        } else if (!(a.changesOkNotConfirmed() || a.changesOkayedAndDone() || a.deleteInProgress())) {
            typeAttribute = Attribute.DFHBMFSE;
        }

        Cursor cursor;
        if (a.detailsNotFetched() || a.detailsNotFound() || a.invalidSearchKeys() || flags.tranFilterNotOk()
                || flags.tranFilterBlank() || a.changesOkayedAndDone() || backedOutNew) {
            cursor = Cursor.TRTYPCD;
        } else if (a.createNewRecord() || message.is(ReturnMessage.NO_CHANGES_DETECTED) || flags.descriptionNotOk()
                || flags.descriptionBlank() || a.changesMade() || a.changesBackedOut() || a.showDetails()) {
            cursor = Cursor.TRTYDSC;
        } else {
            cursor = Cursor.TRTYPCD;
        }

        String type = values.type();
        Color typeColor = Color.MAP_DEFAULT;
        if (flags.tranFilterNotOk() || a.deleteFailed()) {
            typeColor = Color.DFHRED;
        }
        if (flags.tranFilterBlank() && area.isPgmReenter()) {
            type = Alphanumeric.move("*", TypeDetails.TYPE_LENGTH);
            typeColor = Color.DFHRED;
        }
        String description = values.description();
        Color descriptionColor = Color.MAP_DEFAULT;
        boolean searchState = a.detailsNotFetched() || a.detailsNotFound() || a.invalidSearchKeys()
                || flags.tranFilterBlank() || flags.tranFilterNotOk();
        if (!searchState && (flags.descriptionNotOk() || flags.descriptionBlank()) && area.isPgmReenter()) {
            descriptionColor = Color.DFHRED;
            if (flags.descriptionBlank()) {
                description = Alphanumeric.move("*", TypeDetails.DESCRIPTION_LENGTH);
            }
        }
        return new Attributes(new MapField(type, typeAttribute, typeColor),
                new MapField(description, descriptionAttribute, descriptionColor), cursor);
    }

    /** 3391-SETUP-PFKEY-ATTRS: 'ENTER=Process F3=Exit' is dark only on delete confirmation. */
    @BusinessRule({"BR-COTRTUPC-035", "BR-COTRTUPC-041"})
    static Attribute fkeysAttribute(ChangeAction a) {
        return a.confirmDelete() ? Attribute.DFHBMDAR : Attribute.DFHBMASB;
    }

    @BusinessRule("BR-COTRTUPC-041")
    static Attribute fkey04Attribute(ChangeAction a) {
        return a.showDetails() || a.confirmDelete() ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT;
    }

    @BusinessRule("BR-COTRTUPC-041")
    static Attribute fkey05Attribute(ChangeAction a) {
        return a.changesOkNotConfirmed() || a.detailsNotFound() ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT;
    }

    @BusinessRule("BR-COTRTUPC-041")
    static Attribute fkey12Attribute(ChangeAction a) {
        return a.changesOkNotConfirmed() || a.showDetails() || a.detailsNotFound() || a.confirmDelete() || a.createNewRecord()
                ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT;
    }
}
