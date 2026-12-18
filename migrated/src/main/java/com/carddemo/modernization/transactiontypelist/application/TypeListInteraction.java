package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListAid;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListEdits;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFlag;
import com.carddemo.modernization.transactiontypelist.domain.TypeListInputEdits;
import com.carddemo.modernization.transactiontypelist.domain.TypeListLiterals;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMessageArea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListPageNumber;
import com.carddemo.modernization.transactiontypelist.domain.TypeListRow;
import com.carddemo.modernization.transactiontypelist.domain.TypeListScreenBuilder;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSelection;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import com.carddemo.modernization.transactiontypelist.domain.TypeListTask;
import com.carddemo.modernization.transactiontypelist.domain.TypeListText;
import java.time.LocalDateTime;

/**
 * COTRTLIC (transaction CTLI) as a request/response use case: one call is one pseudo-conversational task, in the
 * order of 0000-MAIN (COTRTLIC.cbl:498-915). Every state the program keeps between screens travels in the
 * request and reply COMMAREA values; nothing is kept here between calls.
 */
public final class TypeListInteraction {

    /** SQLCODE -911, named by the legacy at COTRTLIC.cbl:1874. */
    static final int SQLCODE_DEADLOCK = -911;
    /** SQLCODE -532, named by the legacy at COTRTLIC.cbl:1918. */
    static final int SQLCODE_DELETE_RESTRICTED = -532;

    private final TypeListStore store;

    public TypeListInteraction(TypeListStore store) {
        this.store = store;
    }

    public TypeListReply handle(TypeListRequest request) {
        TypeListTask task = entry(request);
        task = freshStart(task);
        if (task.commareaReceived() && task.fromThisProgram()) {
            task = receive(task, request.map());
        }
        task = acceptedKey(task);
        if (task.aid() == TypeListAid.PFK03) {
            return exit(task);
        }
        if (task.aid() == TypeListAid.PFK02 && task.fromThisProgram()) {
            return addScreen(task);
        }
        if (task.aid() != TypeListAid.PFK08) {
            task = task.withProgramArea(task.programArea().withLastPageDisplayed(TypeListCommarea.LAST_PAGE_NOT_SHOWN));
        }
        task = confirmation(task);
        TypeListSqlStatus probe = store.probe();
        if (!probe.isOk()) {
            return connectivityFailure(task, probe);
        }
        return decide(task, request.now());
    }

    /** Lines 500-532: INITIALIZE, then either a direct start or the COMMAREA the caller passed. */
    @BusinessRule("BR-COTRTLIC-001")
    private static TypeListTask entry(TypeListRequest request) {
        TypeListAid aid = TypeListAid.of(request.key());
        if (request.commarea().isEmpty()) {
            CardDemoCommarea initial = CardDemoCommarea.initial();
            CardDemoCommarea ca = initial.withNavigation(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, initial.toTranid(),
                    initial.toProgram()).withUserType(CardDemoCommarea.USER_TYPE_ADMIN).withPgmContext(CardDemoCommarea.PGM_ENTER)
                    .withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET);
            return TypeListTask.start(false, ca, TypeListCommarea.firstPage(), aid);
        }
        return TypeListTask.start(true, request.commarea().get(), request.programArea().orElseGet(TypeListCommarea::initialized), aid);
    }

    /** Lines 544-554: entry from another program, or PF3 coming back from the add screen, forgets the past. */
    @BusinessRule("BR-COTRTLIC-001")
    private static TypeListTask freshStart(TypeListTask task) {
        CardDemoCommarea ca = task.commarea();
        boolean entered = ca.pgmContext() == CardDemoCommarea.PGM_ENTER && !task.fromThisProgram();
        boolean backFromAdd = task.aid() == TypeListAid.PFK03 && TypeListLiterals.ADD_TRANID.equals(ca.fromTranid());
        if (!entered && !backFromAdd) {
            return task;
        }
        return task.withProgramArea(TypeListCommarea.firstPage())
                .withCommarea(ca.withPgmContext(CardDemoCommarea.PGM_ENTER).withLastMap(TypeListLiterals.THIS_MAP, ca.lastMapset()))
                .withAid(TypeListAid.ENTER);
    }

    /** 1000-RECEIVE-MAP (lines 919-925), including the 9100 filter count inside the cross edits. */
    @BusinessRule({"BR-COTRTLIC-002", "BR-COTRTLIC-008"})
    private TypeListTask receive(TypeListTask task, TypeListMapInput map) {
        TypeListInputEdits.Step step = TypeListInputEdits.receiveAndEdit(map, task.programArea(), task.messages());
        if (TypeListInputEdits.needsCount(step.edits())) {
            step = TypeListInputEdits.crossEdit(step, store.countMatching(step.edits().filters().criteria()));
        }
        return task.withEdits(step.edits()).withProgramArea(step.programArea()).withMessages(step.messages());
    }

    /** Lines 574-587: keys without a function here, and PF10 with nothing pending, are processed as Enter. */
    @BusinessRule({"BR-COTRTLIC-002", "BR-COTRTLIC-018"})
    private static TypeListTask acceptedKey(TypeListTask task) {
        TypeListAid aid = task.aid();
        TypeListCommarea area = task.programArea();
        boolean valid = aid == TypeListAid.ENTER || aid == TypeListAid.PFK02 || aid == TypeListAid.PFK03 || aid == TypeListAid.PFK07
                || aid == TypeListAid.PFK08 || aid == TypeListAid.PFK10 && (area.deleteRequested() || area.updateRequested());
        return valid ? task : task.withAid(TypeListAid.ENTER);
    }

    /** Lines 591-625: SYNCPOINT, then XCTL to the caller or the admin menu with only the common area. */
    @BusinessRule({"BR-COTRTLIC-003", "BR-COTRTLIC-031"})
    private TypeListReply exit(TypeListTask task) {
        CardDemoCommarea ca = task.commarea();
        String toTranid = blankOrThis(ca.fromTranid(), TypeListLiterals.THIS_TRANID) ? TypeListLiterals.ADMIN_TRANID : ca.fromTranid();
        String toProgram = blankOrThis(ca.fromProgram(), TypeListLiterals.THIS_PROGRAM) ? TypeListLiterals.ADMIN_PROGRAM : ca.fromProgram();
        CardDemoCommarea passed = ca.withNavigation(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, toTranid, toProgram)
                .withUserType(CardDemoCommarea.USER_TYPE_ADMIN).withPgmContext(CardDemoCommarea.PGM_ENTER)
                .withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET);
        store.syncpoint();
        return TypeListReply.transfer(toProgram, passed);
    }

    private static boolean blankOrThis(String value, String self) {
        return TypeListText.isLowValues(value) || TypeListText.isSpaces(value) || self.equals(value);
    }

    /**
     * Lines 630-652: XCTL to COTRTUPC with only the common area, user type changed to 'U', no SYNCPOINT. The next
     * map names and 'PF03 pressed. Exiting' set at lines 640-642 stay in this task's work area and are lost.
     */
    @BusinessRule({"BR-COTRTLIC-004", "BR-COTRTLIC-031"})
    private static TypeListReply addScreen(TypeListTask task) {
        CardDemoCommarea ca = task.commarea();
        CardDemoCommarea passed = ca.withNavigation(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, ca.toTranid(),
                TypeListLiterals.ADD_PROGRAM).withUserType(CardDemoCommarea.USER_TYPE_USER).withPgmContext(CardDemoCommarea.PGM_ENTER)
                .withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET);
        return TypeListReply.transfer(TypeListLiterals.ADD_PROGRAM, passed);
    }

    /**
     * Lines 666-678: PF10 stays PF10 only when something is pending and neither filter nor the selected row changed
     * this turn. Which action is pending is not compared with the code now on screen (reproduced, BR-COTRTLIC-018).
     */
    @BusinessRule({"BR-COTRTLIC-013", "BR-COTRTLIC-016", "BR-COTRTLIC-018"})
    private static TypeListTask confirmation(TypeListTask task) {
        if (task.aid() != TypeListAid.PFK10) {
            return task;
        }
        TypeListCommarea area = task.programArea();
        TypeListEdits edits = task.edits();
        boolean confirmed = (area.deleteRequested() || area.updateRequested()) && edits.filters().noneChanged()
                && edits.selection().rowSelectionChanged() == TypeListFlag.LOW_VALUES;
        return confirmed ? task : task.withAid(TypeListAid.ENTER);
    }

    /**
     * Lines 684-691: a failed priming query replaces the screen with WS-LONG-MSG and ends the task without TRANSID
     * or COMMAREA, so the conversation and its list state are lost.
     */
    @BusinessRule({"BR-COTRTLIC-025", "BR-COTRTLIC-026"})
    private static TypeListReply connectivityFailure(TypeListTask task, TypeListSqlStatus probe) {
        TypeListMessageArea msgs = task.messages().db2(TypeListLiterals.DB2_ACCESS_FAILURE, probe);
        return TypeListReply.sendText(msgs.longMsg());
    }

    /** The EVALUATE of lines 698-879. */
    @BusinessRule({"BR-COTRTLIC-019", "BR-COTRTLIC-020", "BR-COTRTLIC-021", "BR-COTRTLIC-022"})
    private TypeListReply decide(TypeListTask start, LocalDateTime now) {
        TypeListTask task = start;
        TypeListAid aid = task.aid();
        TypeListCommarea area = task.programArea();
        TypeListSelection selection = task.edits().selection();
        boolean fromThis = task.fromThisProgram();
        if (task.edits().inputError()) {
            return inputError(task, now);
        }
        if (aid == TypeListAid.PFK07 && area.isFirstPage()) {
            return send(TypeListPageReads.readForward(task.withStartKey(area.firstTrCode()), store), now);
        }
        if (aid == TypeListAid.PFK03 || task.commarea().pgmContext() == CardDemoCommarea.PGM_REENTER && !fromThis) {
            return reentry(task, now);
        }
        if (aid == TypeListAid.PFK08 && area.nextPageInd() == TypeListFlag.YES) {
            task = task.withStartKey(area.lastTrCode()).withProgramArea(area.withScreenNum(TypeListPageNumber.next(area.screenNum())));
            task = TypeListPageReads.readForward(task, store);
            return send(task.withEdits(task.edits().withSelection(task.edits().selection().withFlagsCleared())), now);
        }
        if (aid == TypeListAid.PFK07) {
            task = task.withStartKey(area.firstTrCode()).withProgramArea(area.withScreenNum(TypeListPageNumber.previous(area.screenNum())));
            task = TypeListPageReads.readBackward(task, store);
            return send(task.withEdits(task.edits().withSelection(task.edits().selection().withFlagsCleared())), now);
        }
        if (aid == TypeListAid.ENTER && selection.deletesRequested() > 0 && fromThis) {
            return requestAction(task, now);
        }
        if (aid == TypeListAid.PFK10 && selection.deletesRequested() > 0 && fromThis) {
            return confirmDelete(task, now);
        }
        if (aid == TypeListAid.ENTER && selection.updatesRequested() > 0 && fromThis) {
            return requestAction(task, now);
        }
        if (aid == TypeListAid.PFK10 && selection.updatesRequested() > 0 && fromThis) {
            return confirmUpdate(task, now);
        }
        return send(TypeListPageReads.readForward(task.withStartKey(area.firstTrCode()), store), now);
    }

    /** Lines 699-720: the page is re-read unless a filter is in error, in which case the saved rows are shown. */
    @BusinessRule({"BR-COTRTLIC-005", "BR-COTRTLIC-008", "BR-COTRTLIC-010", "BR-COTRTLIC-022"})
    private TypeListReply inputError(TypeListTask start, LocalDateTime now) {
        CardDemoCommarea ca = start.commarea();
        TypeListTask task = start.withCommarea(ca.withNavigation(ca.fromTranid(), TypeListLiterals.THIS_PROGRAM, ca.toTranid(), ca.toProgram())
                .withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET)).withStartKey(start.programArea().firstTrCode());
        if (!task.edits().filters().anyNotOk()) {
            task = TypeListPageReads.readForward(task, store);
        }
        return send(task, now);
    }

    /** Lines 738-762: re-entry from another program resets everything and shows page 1; the PF3 WHEN is unreachable. */
    @BusinessRule({"BR-COTRTLIC-001", "BR-COTRTLIC-003"})
    private TypeListReply reentry(TypeListTask start, LocalDateTime now) {
        CardDemoCommarea initial = CardDemoCommarea.initial();
        CardDemoCommarea ca = initial.withNavigation(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, initial.toTranid(),
                initial.toProgram()).withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET)
                .withUserType(CardDemoCommarea.USER_TYPE_ADMIN).withPgmContext(CardDemoCommarea.PGM_ENTER);
        TypeListCommarea area = TypeListCommarea.firstPage();
        TypeListTask task = start.withMiscStorageReset().withCommarea(ca).withProgramArea(area).withStartKey(area.firstTrCode());
        return send(TypeListPageReads.readForward(task, store), now);
    }

    /** Lines 794-806 and 838-850: Enter with one D or U re-reads the page and asks for PF10. */
    @BusinessRule({"BR-COTRTLIC-012", "BR-COTRTLIC-015"})
    private TypeListReply requestAction(TypeListTask start, LocalDateTime now) {
        TypeListTask task = start.withStartKey(start.programArea().firstTrCode());
        if (!task.edits().filters().anyNotOk()) {
            task = TypeListPageReads.readForward(task, store);
        }
        return send(task, now);
    }

    /**
     * Lines 810-834: delete, show the saved rows without re-reading, then wipe the whole COMMAREA after a success
     * (common area included, reproduced, BR-COTRTLIC-013).
     */
    @BusinessRule({"BR-COTRTLIC-013", "BR-COTRTLIC-014"})
    private TypeListReply confirmDelete(TypeListTask start, LocalDateTime now) {
        TypeListTask task = deleteRecord(start);
        task = task.withDeleted(task.programArea().deleteFlag() == TypeListFlag.LOW_VALUES);
        TypeListScreenBuilder.Sent sent = TypeListScreenBuilder.build(task, now);
        TypeListTask after = sent.task();
        if (after.deleted()) {
            after = after.withMiscStorageReset().withCommarea(CardDemoCommarea.initial().withPgmContext(CardDemoCommarea.PGM_ENTER))
                    .withProgramArea(TypeListCommarea.firstPage());
        }
        return commonReturn(after, sent);
    }

    /** Lines 854-868: update, then re-read the page from the same first key; the task then ends normally. */
    @BusinessRule({"BR-COTRTLIC-016", "BR-COTRTLIC-017"})
    private TypeListReply confirmUpdate(TypeListTask start, LocalDateTime now) {
        TypeListTask task = updateRecord(start);
        if (task.programArea().updateFlag() == TypeListFlag.LOW_VALUES) {
            task = task.withUpdateCompleted();
        }
        task = task.withStartKey(task.programArea().firstTrCode());
        return send(TypeListPageReads.readForward(task, store), now);
    }

    /**
     * 9200-UPDATE-RECORD (lines 1841-1894). The type code is the row's TRTTYPI as received now; the description is
     * the trimmed text stored with the declared length of the 50-byte field, so it is padded to 50 (reproduced,
     * BR-COTRTLIC-016). A positive SQLCODE other than +100 matches no WHEN: nothing happens.
     */
    @BusinessRule({"BR-COTRTLIC-016", "BR-COTRTLIC-017"})
    private TypeListTask updateRecord(TypeListTask task) {
        TypeListSelection s = task.edits().selection();
        TypeListRow row = s.rowIn(s.selectedRow());
        String description = TypeListText.pad(TypeListText.trim(row.description()), TypeListRow.DESCRIPTION_LENGTH);
        TypeListSqlStatus status = store.saveDescription(row.code(), description);
        TypeListCommarea area = task.programArea();
        TypeListMessageArea msgs = task.messages();
        if (status.isOk()) {
            store.syncpoint();
            return task.withProgramArea(area.withUpdateFlag(TypeListFlag.LOW_VALUES));
        }
        if (status.isNotFound()) {
            return task.withProgramArea(area.withUpdateFlag(TypeListFlag.YES)).withMessages(msgs.db2IfOff(TypeListLiterals.UPDATE_NOT_FOUND, status));
        }
        if (status.sqlcode() == SQLCODE_DEADLOCK) {
            return task.withProgramArea(area.withUpdateFlag(TypeListFlag.YES)).withEdits(task.edits().withInputError())
                    .withMessages(msgs.db2IfOff(TypeListLiterals.UPDATE_DEADLOCK, status));
        }
        if (status.sqlcode() < 0) {
            return task.withProgramArea(area.withUpdateFlag(TypeListFlag.YES)).withMessages(msgs.db2IfOff(TypeListLiterals.UPDATE_FAILED, status));
        }
        return task;
    }

    /** 9300-DELETE-RECORD (lines 1900-1940): -532 keeps the delete pending; any other failure leaves the flag alone. */
    @BusinessRule({"BR-COTRTLIC-013", "BR-COTRTLIC-014"})
    private TypeListTask deleteRecord(TypeListTask task) {
        TypeListSelection s = task.edits().selection();
        TypeListSqlStatus status = store.discard(s.rowIn(s.selectedRow()).code());
        TypeListCommarea area = task.programArea();
        if (status.isOk()) {
            store.syncpoint();
            return task.withProgramArea(area.withDeleteFlag(TypeListFlag.LOW_VALUES));
        }
        if (status.sqlcode() == SQLCODE_DELETE_RESTRICTED) {
            return task.withProgramArea(area.withDeleteFlag(TypeListFlag.YES))
                    .withMessages(task.messages().db2IfOff(TypeListLiterals.DELETE_CHILD_ROWS, status));
        }
        return task.withMessages(task.messages().db2IfOff(TypeListLiterals.DELETE_FAILED, status));
    }

    private static TypeListReply send(TypeListTask task, LocalDateTime now) {
        TypeListScreenBuilder.Sent sent = TypeListScreenBuilder.build(task, now);
        return commonReturn(sent.task(), sent);
    }

    /** COMMON-RETURN (lines 899-915): stamp this screen as the caller and RETURN TRANSID CTLI with the COMMAREA. */
    @BusinessRule({"BR-COTRTLIC-027", "BR-COTRTLIC-031"})
    private static TypeListReply commonReturn(TypeListTask task, TypeListScreenBuilder.Sent sent) {
        CardDemoCommarea ca = task.commarea();
        CardDemoCommarea stamped = ca.withNavigation(TypeListLiterals.THIS_TRANID, TypeListLiterals.THIS_PROGRAM, ca.toTranid(), ca.toProgram())
                .withLastMap(TypeListLiterals.THIS_MAP, TypeListLiterals.THIS_MAPSET);
        return TypeListReply.sendMap(sent.screen(), stamped, task.programArea(), TypeListLiterals.THIS_TRANID);
    }
}
