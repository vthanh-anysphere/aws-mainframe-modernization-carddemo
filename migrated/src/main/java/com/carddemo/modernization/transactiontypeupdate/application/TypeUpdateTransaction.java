package com.carddemo.modernization.transactiontypeupdate.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.AbendData;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.shared.domain.ScreenDateTime;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateEdits;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateFlag;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKeys;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateMessages;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateRow;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateScreenBuilder;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateWork;

/**
 * Transaction CTTU (program COTRTUPC) as a use case: one call is one pseudo-conversational task. It replays
 * 0000-MAIN (COTRTUPC.cbl:345-571) in the legacy order: load the COMMAREA, store the key, check it, apply the
 * automatic reset, then act on the key and the stored state, send the screen and return the COMMAREA.
 */
public final class TypeUpdateTransaction {

    private static final String ABEND_CODE = "9999";
    /** CDEMO-LAST-MAPSET PIC X(7). */
    private static final int LAST_MAPSET_WIDTH = 7;

    private final TypeUpdateStore store;
    private final TypeUpdateClock clock;

    public TypeUpdateTransaction(TypeUpdateStore store, TypeUpdateClock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** EXEC CICS HANDLE ABEND LABEL(ABEND-ROUTINE) around the whole task (COTRTUPC.cbl:348-350). */
    @BusinessRule({"BR-COTRTUPC-035", "BR-COTRTUPC-045"})
    public TypeUpdateResult handle(TypeUpdateRequest request) {
        try {
            return main(request);
        } catch (TypeUpdateAbend abend) {
            return abendRoutine(abend.abendMessage());
        } catch (TypeUpdateStoreFailure failure) {
            return abendRoutine(TypeUpdateText.spaces(AbendData.initial().message().length()));
        }
    }

    /** ABEND-ROUTINE (COTRTUPC.cbl:1675-1698): ABEND-MSG starts as spaces, so its LOW-VALUES default never applies. */
    @BusinessRule({"BR-COTRTUPC-034", "BR-COTRTUPC-035", "BR-COTRTUPC-045"})
    private static TypeUpdateResult abendRoutine(String abendMessage) {
        AbendData initial = AbendData.initial();
        String message = TypeUpdateText.fit(abendMessage, initial.message().length());
        if (TypeUpdateText.isAll(message, TypeUpdateText.LOW_VALUE)) {
            message = TypeUpdateText.fit(TypeUpdateMessages.UNEXPECTED_ABEND, initial.message().length());
        }
        return new TypeUpdateResult.Abended(new AbendData(ABEND_CODE, TypeUpdateMessages.THIS_PROGRAM, initial.reason(), message));
    }

    @BusinessRule({"BR-COTRTUPC-001", "BR-COTRTUPC-003", "BR-COTRTUPC-004"})
    private TypeUpdateResult main(TypeUpdateRequest request) {
        TypeUpdateKey aid = request.key().stored();
        CardDemoCommarea common;
        TypeUpdateCommarea program;
        if (request.commarea().isEmpty()) {
            common = CardDemoCommarea.initial().withPgmContext(CardDemoCommarea.PGM_ENTER);
            program = TypeUpdateCommarea.initial().withState(TypeUpdateState.NOT_FETCHED);
        } else {
            common = request.commarea().get();
            program = request.programArea().orElseGet(TypeUpdateCommarea::initial);
        }
        TypeUpdateWork w = TypeUpdateWork.start(common, program, aid);
        w = TypeUpdateKeys.check(w);
        w = TypeUpdateKeys.resetIfFinished(w);

        if (aid == TypeUpdateKey.PF3) {
            return exit(w);
        }
        if (freshStart(w)) {
            return startScreen(w);
        }
        if (aid == TypeUpdateKey.PF4 && w.isState(TypeUpdateState.CONFIRM_DELETE)) {
            return send(deleteProcessing(w.withState(TypeUpdateState.START_DELETE)));
        }
        if (aid == TypeUpdateKey.PF4 && w.isState(TypeUpdateState.SHOW_DETAILS)) {
            return send(askDeleteConfirmation(w));
        }
        if (aid == TypeUpdateKey.PF5 && w.isState(TypeUpdateState.DETAILS_NOT_FOUND)) {
            return send(startAdd(w));
        }
        if (aid == TypeUpdateKey.PF5 && w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)) {
            return send(writeProcessing(w));
        }
        if (aid == TypeUpdateKey.PF12 && (w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)
                || w.isState(TypeUpdateState.CONFIRM_DELETE) || w.isState(TypeUpdateState.SHOW_DETAILS))) {
            return send(decideAction(w.withFound(true)));
        }
        if (w.messageIs(TypeUpdateMessages.INVALID_KEY_PRESSED)) {
            return send(w);
        }
        return send(decideAction(processInputs(w, request)));
    }

    /** F3 (COTRTUPC.cbl:429-460): back to the caller, or the admin menu when none is recorded. */
    @BusinessRule({"BR-COTRTUPC-007", "BR-COTRTUPC-041"})
    private TypeUpdateResult exit(TypeUpdateWork w) {
        CardDemoCommarea c = w.common();
        String toTranid = TypeUpdateText.isLowValuesOrSpaces(c.fromTranid()) ? TypeUpdateMessages.ADMIN_TRANID : c.fromTranid();
        String toProgram = TypeUpdateText.isLowValuesOrSpaces(c.fromProgram()) ? TypeUpdateMessages.ADMIN_PROGRAM : c.fromProgram();
        CardDemoCommarea out = c.withNavigation(TypeUpdateMessages.THIS_TRANID, TypeUpdateMessages.THIS_PROGRAM, toTranid, toProgram)
                .withUserType(CardDemoCommarea.USER_TYPE_ADMIN)
                .withPgmContext(CardDemoCommarea.PGM_ENTER)
                .withLastMap(TypeUpdateMessages.THIS_MAP, TypeUpdateText.fit(TypeUpdateMessages.THIS_MAPSET, LAST_MAPSET_WIDTH));
        store.commit();
        return new TypeUpdateResult.Transferred(toProgram, out);
    }

    /** The first-entry WHENs of 0000-MAIN (COTRTUPC.cbl:465-470). */
    @BusinessRule({"BR-COTRTUPC-002", "BR-COTRTUPC-041"})
    private static boolean freshStart(TypeUpdateWork w) {
        CardDemoCommarea c = w.common();
        boolean reenter = c.pgmContext() == CardDemoCommarea.PGM_REENTER;
        return (!reenter && TypeUpdateText.equalsPadded(c.fromProgram(), TypeUpdateMessages.ADMIN_PROGRAM))
                || (!reenter && TypeUpdateText.equalsPadded(c.fromProgram(), TypeUpdateMessages.LIST_PROGRAM))
                || (c.pgmContext() == CardDemoCommarea.PGM_ENTER && w.isState(TypeUpdateState.NOT_FETCHED));
    }

    /** Clear the saved context and ask for a code (COTRTUPC.cbl:471-478). */
    @BusinessRule({"BR-COTRTUPC-002", "BR-COTRTUPC-008"})
    private TypeUpdateResult startScreen(TypeUpdateWork input) {
        CardDemoCommarea c = input.common();
        TypeUpdateWork w = input.withProgram(TypeUpdateCommarea.initial()).clearedStorage()
                .withCommon(withAccount(c, 0, c.acctStatus(), c.cardNum()));
        TypeUpdateScreenBuilder.Sent sent = TypeUpdateScreenBuilder.send(w, now());
        TypeUpdateWork after = sent.work().withCommon(sent.work().common().withPgmContext(CardDemoCommarea.PGM_REENTER))
                .withState(TypeUpdateState.NOT_FETCHED);
        return new TypeUpdateResult.Shown(sent.screen(), after.common(), after.program());
    }

    /** F4 on the details screen (COTRTUPC.cbl:493-498): ask for confirmation without reading the screen. */
    @BusinessRule("BR-COTRTUPC-030")
    private static TypeUpdateWork askDeleteConfirmation(TypeUpdateWork w) {
        return w.withState(TypeUpdateState.CONFIRM_DELETE);
    }

    /** F5 on the not-found screen (COTRTUPC.cbl:503-508): add mode without reading the screen. */
    @BusinessRule("BR-COTRTUPC-017")
    private static TypeUpdateWork startAdd(TypeUpdateWork w) {
        return w.withState(TypeUpdateState.CREATE_NEW_RECORD);
    }

    /** 1000-PROCESS-INPUTS (COTRTUPC.cbl:625-636): RECEIVE MAP (response not checked), store, edit. */
    @BusinessRule({"BR-COTRTUPC-036", "BR-COTRTUPC-012", "BR-COTRTUPC-018"})
    private static TypeUpdateWork processInputs(TypeUpdateWork w, TypeUpdateRequest request) {
        TypeUpdateWork stored = TypeUpdateEdits.storeMapInNew(w, request.typeCodeField(), request.descriptionField());
        return TypeUpdateEdits.editMapInputs(stored, request.typeCodeField());
    }

    /** 2000-DECIDE-ACTION (COTRTUPC.cbl:978-1082). */
    @BusinessRule({"BR-COTRTUPC-011", "BR-COTRTUPC-014", "BR-COTRTUPC-015", "BR-COTRTUPC-020", "BR-COTRTUPC-021",
            "BR-COTRTUPC-028", "BR-COTRTUPC-029", "BR-COTRTUPC-030", "BR-COTRTUPC-034", "BR-COTRTUPC-039"})
    private TypeUpdateWork decideAction(TypeUpdateWork input) {
        TypeUpdateWork w = input;
        if (w.isState(TypeUpdateState.NOT_FETCHED) || w.aid() == TypeUpdateKey.PF12) {
            if (w.typeFlag() == TypeUpdateFlag.VALID) {
                w = readTrantype(w.withMessage(TypeUpdateMessages.RETURN_MSG_OFF));
                return w.withState(w.found() ? TypeUpdateState.SHOW_DETAILS : TypeUpdateState.DETAILS_NOT_FOUND);
            }
            if (w.isState(TypeUpdateState.CONFIRM_DELETE)) {
                return w.withMessage(TypeUpdateMessages.DELETE_WAS_CANCELLED).withState(TypeUpdateState.NOT_FETCHED);
            }
            if (w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)) {
                return w.withMessage(TypeUpdateMessages.UPDATE_WAS_CANCELLED).withState(TypeUpdateState.CHANGES_BACKED_OUT);
            }
            return w.withState(TypeUpdateState.NOT_FETCHED);
        }
        if (w.isState(TypeUpdateState.CONFIRM_DELETE) && w.aid() == TypeUpdateKey.PF12) {
            return w.withState(TypeUpdateState.CONFIRM_DELETE);
        }
        if (w.isState(TypeUpdateState.SHOW_DETAILS)) {
            boolean keep = w.inputError() || w.messageIs(TypeUpdateMessages.NO_CHANGES_DETECTED)
                    || w.messageIs(TypeUpdateMessages.INVALID_KEY);
            return keep ? w : w.withState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
        }
        if (w.isState(TypeUpdateState.CHANGES_NOT_OK)) {
            return w;
        }
        if (w.isState(TypeUpdateState.CHANGES_BACKED_OUT)) {
            return w.withState(TypeUpdateState.CHANGES_NOT_OK);
        }
        if (w.isState(TypeUpdateState.INVALID_SEARCH_KEYS)) {
            return w;
        }
        if (w.aid() == TypeUpdateKey.PF5 && w.isState(TypeUpdateState.DETAILS_NOT_FOUND)) {
            return w.withState(TypeUpdateState.CREATE_NEW_RECORD);
        }
        if (w.isState(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED)) {
            return w;
        }
        if (w.isState(TypeUpdateState.CHANGES_OKAYED_AND_DONE)) {
            TypeUpdateWork shown = w.withState(TypeUpdateState.SHOW_DETAILS);
            CardDemoCommarea c = shown.common();
            if (TypeUpdateText.isLowValuesOrSpaces(c.fromTranid())) {
                shown = shown.withCommon(withAccount(c, 0, String.valueOf(TypeUpdateText.LOW_VALUE), 0));
            }
            return shown;
        }
        throw new TypeUpdateAbend(TypeUpdateMessages.UNEXPECTED_DATA_SCENARIO);
    }

    /** 9000-READ-TRANTYPE, 9100-GET-TRANSACTION-TYPE and 9500-STORE-FETCHED-DATA (COTRTUPC.cbl:1447-1530). */
    @BusinessRule({"BR-COTRTUPC-011", "BR-COTRTUPC-014", "BR-COTRTUPC-015", "BR-COTRTUPC-044"})
    private TypeUpdateWork readTrantype(TypeUpdateWork input) {
        TypeUpdateWork w = input.withProgram(input.program().withOld(TypeUpdateText.spaces(TypeUpdateCommarea.TYPE_WIDTH),
                TypeUpdateText.spaces(TypeUpdateCommarea.DESCRIPTION_WIDTH)));
        TypeUpdateRow row = store.find(w.program().newType());
        int sqlcode = mapped(row.sql(), "SELECT");
        w = w.withDisplaySqlcode(TypeUpdateSqlResult.display(sqlcode));
        if (sqlcode == TypeUpdateSqlResult.SUCCESS) {
            w = w.withFound(true);
        } else if (sqlcode == TypeUpdateSqlResult.NOT_FOUND) {
            w = w.withInputError(true).withTypeFlag(TypeUpdateFlag.NOT_OK).withFirstMessage(TypeUpdateMessages.RECORD_NOT_FOUND);
        } else if (sqlcode < 0) {
            w = w.withInputError(true).withTypeFlag(TypeUpdateFlag.NOT_OK);
            if (w.messageOff()) {
                w = w.withStringIntoMessage(TypeUpdateMessages.READ_ERROR_PREFIX, TypeUpdateMessages.READ_ERROR_TABLE,
                        w.displaySqlcode(), ":", row.sql().sqlerrm());
            }
        }
        if (w.typeFlag() == TypeUpdateFlag.NOT_OK) {
            return w;
        }
        return w.withProgram(w.program().withOld(TypeUpdateText.fit(row.type(), TypeUpdateCommarea.TYPE_WIDTH),
                TypeUpdateText.fit(row.description(), TypeUpdateCommarea.DESCRIPTION_WIDTH)));
    }

    /**
     * 9600-WRITE-PROCESSING (COTRTUPC.cbl:1531-1595): update the description of the new code, insert on +100. The
     * description is the trimmed text in 50 characters with a length of 50, so it is stored padded with spaces.
     */
    @BusinessRule({"BR-COTRTUPC-022", "BR-COTRTUPC-023", "BR-COTRTUPC-024", "BR-COTRTUPC-025", "BR-COTRTUPC-026",
            "BR-COTRTUPC-044"})
    private TypeUpdateWork writeProcessing(TypeUpdateWork input) {
        String type = input.program().newType();
        String description = TypeUpdateText.fit(TypeUpdateText.trim(input.program().newDescription()), TypeUpdateCommarea.DESCRIPTION_WIDTH);
        TypeUpdateSqlResult update = store.saveDescription(type, description);
        int sqlcode = mapped(update, "UPDATE");
        TypeUpdateWork w = input.withDisplaySqlcode(TypeUpdateSqlResult.display(sqlcode));
        if (sqlcode == TypeUpdateSqlResult.SUCCESS) {
            store.commit();
        } else if (sqlcode == TypeUpdateSqlResult.NOT_FOUND) {
            w = insertRecord(w, type, description);
        } else if (sqlcode == TypeUpdateSqlResult.LOCK_FAILED) {
            w = w.withInputError(true).withFirstMessage(TypeUpdateMessages.COULD_NOT_LOCK_REC_FOR_UPDATE);
        } else if (sqlcode < 0) {
            w = w.withMessage(TypeUpdateMessages.TABLE_UPDATE_FAILED).withStringIntoMessage(TypeUpdateMessages.UPDATE_ERROR_PREFIX,
                    TypeUpdateMessages.UPDATE_ERROR_TABLE, w.displaySqlcode(), ":", update.sqlerrm());
        }
        if (w.messageIs(TypeUpdateMessages.COULD_NOT_LOCK_REC_FOR_UPDATE)) {
            return w.withState(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR);
        }
        if (w.messageIs(TypeUpdateMessages.TABLE_UPDATE_FAILED)) {
            return w.withState(TypeUpdateState.CHANGES_OKAYED_BUT_FAILED);
        }
        if (w.messageIs(TypeUpdateMessages.DATA_WAS_CHANGED_BEFORE_UPDATE)) {
            return w.withState(TypeUpdateState.SHOW_DETAILS);
        }
        return w.withState(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
    }

    /**
     * 9700-INSERT-RECORD (COTRTUPC.cbl:1596-1623). The message shows WS-DISP-SQLCODE of the preceding update (+100),
     * not the insert's; the insert's outcome is only tested for zero, so a failure the target cannot map to an
     * SQLCODE still takes this branch.
     */
    @BusinessRule({"BR-COTRTUPC-022", "BR-COTRTUPC-026", "BR-COTRTUPC-027"})
    private TypeUpdateWork insertRecord(TypeUpdateWork w, String type, String description) {
        TypeUpdateSqlResult insert = store.saveNew(type, description);
        if (!insert.isUnmapped() && insert.code() == TypeUpdateSqlResult.SUCCESS) {
            store.commit();
            return w;
        }
        return w.withMessage(TypeUpdateMessages.TABLE_UPDATE_FAILED).withStringIntoMessage(TypeUpdateMessages.INSERT_ERROR_PREFIX,
                TypeUpdateMessages.UPDATE_ERROR_TABLE, w.displaySqlcode(), ":", insert.sqlerrm());
    }

    /** 9800-DELETE-PROCESSING (COTRTUPC.cbl:1624-1666): delete the originally fetched code. */
    @BusinessRule({"BR-COTRTUPC-031", "BR-COTRTUPC-032", "BR-COTRTUPC-033", "BR-COTRTUPC-044"})
    private TypeUpdateWork deleteProcessing(TypeUpdateWork input) {
        TypeUpdateSqlResult delete = store.purge(input.program().oldType());
        int sqlcode = mapped(delete, "DELETE");
        TypeUpdateWork w = input.withDisplaySqlcode(TypeUpdateSqlResult.display(sqlcode));
        if (sqlcode == TypeUpdateSqlResult.SUCCESS) {
            w = w.withState(TypeUpdateState.DELETE_DONE);
            store.commit();
            return w;
        }
        if (sqlcode == TypeUpdateSqlResult.CHILD_ROWS_EXIST) {
            return w.withMessage(TypeUpdateMessages.RECORD_DELETE_FAILED).withStringIntoMessage(TypeUpdateMessages.CHILD_RECORDS_PREFIX,
                    TypeUpdateMessages.SQLCODE_LABEL, w.displaySqlcode(), ":", delete.sqlerrm(), delete.sqlerrm());
        }
        return w.withMessage(TypeUpdateMessages.RECORD_DELETE_FAILED).withState(TypeUpdateState.DELETE_FAILED)
                .withStringIntoMessage(TypeUpdateMessages.DELETE_FAILED_PREFIX, TypeUpdateMessages.SQLCODE_LABEL,
                        w.displaySqlcode(), ":", delete.sqlerrm());
    }

    /** 3000-SEND-MAP, then COMMON-RETURN. */
    private TypeUpdateResult send(TypeUpdateWork w) {
        TypeUpdateScreenBuilder.Sent sent = TypeUpdateScreenBuilder.send(w, now());
        return new TypeUpdateResult.Shown(sent.screen(), sent.work().common(), sent.work().program());
    }

    private ScreenDateTime now() {
        return ScreenDateTime.of(clock.now());
    }

    /** The SQLCODE of a statement whose branches the legacy chooses by code; a failure without one is an abend (OQ-6-1). */
    private static int mapped(TypeUpdateSqlResult result, String statement) {
        if (result.isUnmapped()) {
            throw new TypeUpdateStoreFailure(statement + " failed with SQLSTATE " + result.unmappedSqlstate()
                    + ", which COTRTUPC names no SQLCODE for (OQ-6-1)");
        }
        return result.code();
    }

    /** CARDDEMO-COMMAREA with CDEMO-ACCT-ID, CDEMO-ACCT-STATUS and CDEMO-CARD-NUM replaced. */
    private static CardDemoCommarea withAccount(CardDemoCommarea c, long acctId, String acctStatus, long cardNum) {
        return new CardDemoCommarea(c.fromTranid(), c.fromProgram(), c.toTranid(), c.toProgram(), c.userId(), c.userType(),
                c.pgmContext(), c.custId(), c.custFname(), c.custMname(), c.custLname(), acctId, acctStatus, cardNum, c.lastMap(),
                c.lastMapset());
    }
}
