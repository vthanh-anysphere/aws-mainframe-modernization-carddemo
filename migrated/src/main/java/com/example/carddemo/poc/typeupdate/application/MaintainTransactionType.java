package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.poc.typeupdate.domain.AbendData;
import com.example.carddemo.poc.typeupdate.domain.Alphanumeric;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.CcardAid;
import com.example.carddemo.poc.typeupdate.domain.ChangeAction;
import com.example.carddemo.poc.typeupdate.domain.EditFlags;
import com.example.carddemo.poc.typeupdate.domain.InputEdits;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.ReturnMessage;
import com.example.carddemo.poc.typeupdate.domain.ScreenPainter;
import com.example.carddemo.poc.typeupdate.domain.SelectResult;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import com.example.carddemo.shared.domain.TransactionType;

/**
 * COTRTUPC, one pseudo-conversational task of transaction CTTU: restore the conversation, check the key, act, paint
 * the screen and return. Paragraphs keep their legacy order, including the branches the catalog records as defects.
 */
public final class MaintainTransactionType {

    private final TransactionTypeTable table;
    private final LegacyProgramFacade legacy;
    private final TaskClock clock;
    private final RecordLayout cardDemoLayout;

    /** {@code cardDemoLayout} is the shared CARDDEMO-COMMAREA layout, which lives in the adapter layer. */
    public MaintainTransactionType(TransactionTypeTable table, LegacyProgramFacade legacy, TaskClock clock,
                                   RecordLayout cardDemoLayout) {
        this.table = table;
        this.legacy = legacy;
        this.clock = clock;
        this.cardDemoLayout = cardDemoLayout;
    }

    /** The working data one task threads through the paragraphs. */
    private record Task(CcardAid aid, CardDemoArea area, ProgramState state, EditFlags flags, ReturnMessage message) {

        Task withArea(CardDemoArea next) {
            return new Task(aid, next, state, flags, message);
        }

        Task withState(ProgramState next) {
            return new Task(aid, area, next, flags, message);
        }

        Task withAction(ChangeAction next) {
            return withState(state.withAction(next));
        }

        Task withFlags(EditFlags next) {
            return new Task(aid, area, state, next, message);
        }

        Task withMessage(ReturnMessage next) {
            return new Task(aid, area, state, flags, next);
        }

        ChangeAction action() {
            return state.action();
        }
    }

    /** What 2000-DECIDE-ACTION leaves: the task, or the abend it raised. */
    private record Decision(Task task, boolean abended) {
    }

    /** 0000-MAIN (COTRTUPC.cbl:345-571). */
    public ScreenReply handle(ScreenRequest request) {
        Task task = receive(request);
        task = checkPfKeys(task);
        task = simulateInitialEntry(task);
        CcardAid aid = task.aid();
        ChangeAction action = task.action();
        CardDemoArea area = task.area();
        if (aid == CcardAid.PFK03) {
            return exit(task);
        }
        if ((!area.isPgmReenter() && area.isFromProgram(CardDemoArea.ADMIN_PROGRAM))
                || (!area.isPgmReenter() && area.isFromProgram(CardDemoArea.LIST_PROGRAM))
                || (area.isPgmEnter() && action.detailsNotFetched())) {
            return initialScreen(task);
        }
        if (aid == CcardAid.PFK04 && action.confirmDelete()) {
            return send(deleteProcessing(task.withAction(ChangeAction.START_DELETE)));
        }
        if (aid == CcardAid.PFK04 && action.showDetails()) {
            return send(confirmDelete(task));
        }
        if (aid == CcardAid.PFK05 && action.detailsNotFound()) {
            return send(startNewRecord(task));
        }
        if (aid == CcardAid.PFK05 && action.changesOkNotConfirmed()) {
            return send(writeProcessing(task));
        }
        if (aid == CcardAid.PFK12 && (action.changesOkNotConfirmed() || action.confirmDelete() || action.showDetails())) {
            return decideAndSend(task.withFlags(task.flags().foundTranType()));
        }
        if (task.message().is(ReturnMessage.INVALID_KEY_PRESSED)) {
            return send(task);
        }
        return decideAndSend(processInputs(task, request));
    }

    /**
     * Lines 352-381. The caller test reads CARDDEMO-COMMAREA before the received area is moved into it, so it sees
     * working storage that nothing has set (BR-COTRTUPC-002); only an empty COMMAREA starts afresh in practice.
     */
    @BusinessRule({"BR-COTRTUPC-002", "BR-COTRTUPC-003", "BR-COTRTUPC-004"})
    private Task receive(ScreenRequest request) {
        CardDemoArea workingStorage = CardDemoArea.uninitialised(cardDemoLayout);
        CcardAid aid = request.aid().stored();
        boolean fresh = request.commarea().isEmpty()
                || (workingStorage.isFromProgram(CardDemoArea.ADMIN_PROGRAM) && !workingStorage.isPgmReenter())
                || (workingStorage.isFromProgram(CardDemoArea.LIST_PROGRAM) && !workingStorage.isPgmReenter());
        if (fresh) {
            CardDemoArea area = CardDemoArea.initialized(cardDemoLayout).withPgmEnter();
            ProgramState state = ProgramState.initialized().withAction(ChangeAction.DETAILS_NOT_FETCHED);
            return new Task(aid, area, state, EditFlags.initialized(), ReturnMessage.off());
        }
        ScreenRequest.Commarea received = request.commarea().orElseThrow();
        return new Task(aid, received.cardDemo(), received.state(), EditFlags.initialized(), ReturnMessage.off());
    }

    /** 0001-CHECK-PFKEYS (COTRTUPC.cbl:577-608). */
    @BusinessRule("BR-COTRTUPC-005")
    private static Task checkPfKeys(Task task) {
        CcardAid aid = task.aid();
        ChangeAction a = task.action();
        boolean valid = aid == CcardAid.PFK03
                || (aid == CcardAid.ENTER && !a.confirmDelete())
                || (aid == CcardAid.PFK04 && (a.showDetails() || a.confirmDelete()))
                || (aid == CcardAid.PFK05 && (a.changesOkNotConfirmed() || a.detailsNotFound() || a.deleteInProgress()))
                || (aid == CcardAid.PFK12 && (a.changesOkNotConfirmed() || a.showDetails() || a.detailsNotFound()
                        || a.confirmDelete() || a.createNewRecord()));
        if (!valid && task.message().isOff()) {
            return task.withMessage(ReturnMessage.of(ReturnMessage.INVALID_KEY_PRESSED));
        }
        return task;
    }

    /** Lines 405-419. */
    @BusinessRule("BR-COTRTUPC-006")
    private static Task simulateInitialEntry(Task task) {
        ChangeAction a = task.action();
        boolean restart = (task.aid() == CcardAid.PFK12 && (a.showDetails() || a.createNewRecord() || a.detailsNotFound()))
                || a.changesOkayedAndDone()
                || a.changesFailed()
                || (a.changesBackedOut() && task.state().oldDetails().isLowValuesOrSpaces())
                || a.deleteDone()
                || a.deleteFailed();
        if (!restart) {
            return task;
        }
        return task.withArea(task.area().withPgmEnter()).withAction(ChangeAction.DETAILS_NOT_FETCHED);
    }

    /** Lines 429-460: SYNCPOINT, then XCTL to the caller with the CardDemo area only. */
    @BusinessRule("BR-COTRTUPC-007")
    private ScreenReply exit(Task task) {
        CardDemoArea area = task.area().forExit();
        table.syncpoint();
        return new ScreenReply.Transferred(legacy.transferControl(area.toProgram(), area));
    }

    /** Lines 465-478. INITIALIZE WS-MISC-STORAGE also clears an "Invalid key pressed" set by 0001. */
    @BusinessRule("BR-COTRTUPC-008")
    private ScreenReply initialScreen(Task task) {
        Task cleared = new Task(task.aid(), task.area().withAccountIdCleared(), ProgramState.initialized(),
                EditFlags.initialized(), ReturnMessage.off());
        ScreenPainter.Painted painted = paint(cleared);
        ProgramState next = painted.state().withAction(ChangeAction.DETAILS_NOT_FETCHED);
        return new ScreenReply.SendMap(painted.screen(), cleared.area().withPgmReenter(), next);
    }

    /** Lines 493-498. */
    @BusinessRule("BR-COTRTUPC-035")
    private static Task confirmDelete(Task task) {
        return task.withAction(ChangeAction.CONFIRM_DELETE);
    }

    /** Lines 503-508. */
    @BusinessRule("BR-COTRTUPC-026")
    private static Task startNewRecord(Task task) {
        return task.withAction(ChangeAction.CREATE_NEW_RECORD);
    }

    /** 1000-PROCESS-INPUTS: RECEIVE MAP, 1150-STORE-MAP-IN-NEW, 1200-EDIT-MAP-INPUTS. */
    @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-010"})
    private static Task processInputs(Task task, ScreenRequest request) {
        ProgramState stored = InputEdits.storeMapInNew(task.state(), task.aid(), request.typeInput(), request.descriptionInput());
        InputEdits.Edited edited = InputEdits.editMapInputs(stored, task.flags(), task.message(), task.aid(), request.typeInput());
        return task.withState(edited.state()).withFlags(edited.flags()).withMessage(edited.message());
    }

    private ScreenReply decideAndSend(Task task) {
        Decision decision = decideAction(task);
        if (decision.abended()) {
            AbendData abend = AbendData.initial().unexpectedDataScenario().abendRoutine();
            return new ScreenReply.Abended(abend, abend.code());
        }
        return send(decision.task());
    }

    /** 2000-DECIDE-ACTION (COTRTUPC.cbl:978-1082): the first matching WHEN wins. */
    @BusinessRule({"BR-COTRTUPC-015", "BR-COTRTUPC-017", "BR-COTRTUPC-025", "BR-COTRTUPC-026", "BR-COTRTUPC-034",
        "BR-COTRTUPC-044", "BR-COTRTUPC-045"})
    private Decision decideAction(Task task) {
        ChangeAction a = task.action();
        CcardAid aid = task.aid();
        if (a.detailsNotFetched() || aid == CcardAid.PFK12) {
            if (task.flags().tranFilterIsValid()) {
                Task read = readTranType(task.withMessage(ReturnMessage.off()));
                ChangeAction next = read.flags().isTranTypeFound() ? ChangeAction.SHOW_DETAILS : ChangeAction.DETAILS_NOT_FOUND;
                return new Decision(read.withAction(next), false);
            }
            if (a.confirmDelete()) {
                return new Decision(task.withMessage(ReturnMessage.of(ReturnMessage.DELETE_WAS_CANCELLED))
                        .withAction(ChangeAction.DETAILS_NOT_FETCHED), false);
            }
            if (a.changesOkNotConfirmed()) {
                return new Decision(task.withMessage(ReturnMessage.of(ReturnMessage.UPDATE_WAS_CANCELLED))
                        .withAction(ChangeAction.CHANGES_BACKED_OUT), false);
            }
            return new Decision(task.withAction(ChangeAction.DETAILS_NOT_FETCHED), false);
        }
        if (a.confirmDelete() && aid == CcardAid.PFK12) {
            return new Decision(task.withAction(ChangeAction.CONFIRM_DELETE), false);
        }
        if (a.showDetails()) {
            boolean hold = task.flags().isInputError() || task.message().is(ReturnMessage.NO_CHANGES_DETECTED)
                    || task.message().is(ReturnMessage.INVALID_KEY);
            return new Decision(hold ? task : task.withAction(ChangeAction.CHANGES_OK_NOT_CONFIRMED), false);
        }
        if (a.changesNotOk() || a.invalidSearchKeys() || a.changesOkNotConfirmed()) {
            return new Decision(task, false);
        }
        if (a.changesBackedOut()) {
            return new Decision(task.withAction(ChangeAction.CHANGES_NOT_OK), false);
        }
        if (aid == CcardAid.PFK05 && a.detailsNotFound()) {
            return new Decision(task.withAction(ChangeAction.CREATE_NEW_RECORD), false);
        }
        if (a.changesOkayedAndDone()) {
            return new Decision(task.withAction(ChangeAction.SHOW_DETAILS).withArea(task.area().afterSavedWithoutCaller()), false);
        }
        return new Decision(task, true);
    }

    /**
     * 9000-READ-TRANTYPE, 9100-GET-TRANSACTION-TYPE and 9500-STORE-FETCHED-DATA (COTRTUPC.cbl:1447-1527). A failed
     * read sets no "found" flag, so the decision step treats it as not found.
     */
    @BusinessRule({"BR-COTRTUPC-015", "BR-COTRTUPC-016", "BR-COTRTUPC-017", "BR-COTRTUPC-020"})
    private Task readTranType(Task task) {
        Task t = task.withState(task.state().withOldDetails(TypeDetails.initialized()));
        String code = t.state().newDetails().type();
        SelectResult selected = table.executeSelect(code);
        SqlResult result = selected.result();
        if (result.isSuccess()) {
            t = t.withFlags(t.flags().foundTranType());
        } else if (result.isNotFound()) {
            t = t.withFlags(t.flags().inputError().withTranFilter(EditFlags.NOT_OK));
            if (t.message().isOff()) {
                t = t.withMessage(ReturnMessage.of(ReturnMessage.RECORD_NOT_FOUND));
            }
        } else if (result.isError()) {
            t = t.withFlags(t.flags().inputError().withTranFilter(EditFlags.NOT_OK));
            if (t.message().isOff()) {
                t = t.withMessage(t.message().string("Error accessing:", " TRANSACTION_TYPE table. SQLCODE:",
                        result.displayed(), ":", result.sqlerrm()));
            }
        }
        if (t.flags().tranFilterNotOk()) {
            return t;
        }
        TypeDetails fetched = selected.row()
                .map(row -> TypeDetails.initialized().withType(row.code()).withDescription(row.description()))
                .orElseGet(() -> TypeDetails.initialized().withType(code));
        return t.withState(t.state().withOldDetails(fetched));
    }

    /**
     * 9600-WRITE-PROCESSING and 9700-INSERT-RECORD (COTRTUPC.cbl:1531-1620). The outcome state is chosen by the
     * text of the error line, which the detailed failure text has already overwritten (BR-COTRTUPC-032).
     */
    @BusinessRule({"BR-COTRTUPC-027", "BR-COTRTUPC-028", "BR-COTRTUPC-029", "BR-COTRTUPC-030", "BR-COTRTUPC-031",
        "BR-COTRTUPC-032", "BR-COTRTUPC-033"})
    private Task writeProcessing(Task task) {
        TypeDetails entered = task.state().newDetails();
        TransactionType row = new TransactionType(entered.type(),
                Alphanumeric.moveTrimmed(entered.description(), TypeDetails.DESCRIPTION_LENGTH));
        SqlResult updated = table.executeUpdate(row);
        String displayed = updated.displayed();
        Task t = task;
        if (updated.isSuccess()) {
            table.syncpoint();
        } else if (updated.isNotFound()) {
            SqlResult inserted = table.executeInsert(row);
            if (inserted.isSuccess()) {
                table.syncpoint();
            } else {
                t = t.withMessage(ReturnMessage.of(ReturnMessage.TABLE_UPDATE_FAILED)
                        .string("Error inserting record into:", " TRANSACTION_TYPE Table. SQLCODE:", displayed, ":", inserted.sqlerrm()));
            }
        } else if (updated.sqlcode() == SqlResult.LOCK_FAILURE) {
            t = t.withFlags(t.flags().inputError());
            if (t.message().isOff()) {
                t = t.withMessage(ReturnMessage.of(ReturnMessage.COULD_NOT_LOCK_REC_FOR_UPDATE));
            }
        } else if (updated.isError()) {
            t = t.withMessage(ReturnMessage.of(ReturnMessage.TABLE_UPDATE_FAILED)
                    .string("Error updating:", " TRANSACTION_TYPE Table. SQLCODE:", displayed, ":", updated.sqlerrm()));
        }
        ChangeAction outcome;
        if (t.message().is(ReturnMessage.COULD_NOT_LOCK_REC_FOR_UPDATE)) {
            outcome = ChangeAction.CHANGES_OKAYED_LOCK_ERROR;
        } else if (t.message().is(ReturnMessage.TABLE_UPDATE_FAILED)) {
            outcome = ChangeAction.CHANGES_OKAYED_BUT_FAILED;
        } else if (t.message().is(ReturnMessage.DATA_WAS_CHANGED_BEFORE_UPDATE)) {
            outcome = ChangeAction.SHOW_DETAILS;
        } else {
            outcome = ChangeAction.CHANGES_OKAYED_AND_DONE;
        }
        return t.withAction(outcome);
    }

    /** 9800-DELETE-PROCESSING (COTRTUPC.cbl:1624-1663): deletes the code that was shown, not the one typed. */
    @BusinessRule({"BR-COTRTUPC-036", "BR-COTRTUPC-037", "BR-COTRTUPC-038"})
    private Task deleteProcessing(Task task) {
        SqlResult deleted = table.executeDelete(task.state().oldDetails().type());
        String displayed = deleted.displayed();
        if (deleted.isSuccess()) {
            Task done = task.withAction(ChangeAction.DELETE_DONE);
            table.syncpoint();
            return done;
        }
        ReturnMessage failed = ReturnMessage.of(ReturnMessage.RECORD_DELETE_FAILED);
        if (deleted.sqlcode() == SqlResult.DELETE_RESTRICTED) {
            return task.withMessage(failed.string("Please delete associated child records first:", "SQLCODE :", displayed, ":",
                    deleted.sqlerrm(), deleted.sqlerrm()));
        }
        return task.withAction(ChangeAction.DELETE_FAILED)
                .withMessage(failed.string("Delete failed with message:", "SQLCODE :", displayed, ":", deleted.sqlerrm()));
    }

    /** 3000-SEND-MAP, then COMMON-RETURN. */
    private ScreenReply send(Task task) {
        ScreenPainter.Painted painted = paint(task);
        return new ScreenReply.SendMap(painted.screen(), task.area(), painted.state());
    }

    private ScreenPainter.Painted paint(Task task) {
        return ScreenPainter.paint(task.area(), task.state(), task.flags(), task.message(), clock.currentDateTime());
    }
}
