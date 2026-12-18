package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.typelist.domain.Aid;
import com.example.carddemo.poc.typelist.domain.Conversation;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.EditResult;
import com.example.carddemo.poc.typelist.domain.EditStep;
import com.example.carddemo.poc.typelist.domain.FilterEdit;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.InputEdits;
import com.example.carddemo.poc.typelist.domain.ListRow;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.ScreenComposer;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.time.LocalDateTime;

/**
 * COTRTLIC (transaction CTLI), one pseudo-conversational task per call: restore the COMMAREA, receive and edit the
 * map, act on the key, and reply with the map and the COMMAREA for the next task, an XCTL, or a Db2 failure text.
 * 0000-MAIN's EVALUATE is kept as one ordered chain so the first matching branch wins, as in the legacy program.
 */
public final class ListTransactionTypes {

    static final String THIS_TRANID = ScreenComposer.THIS_TRANID;
    static final String THIS_PROGRAM = ScreenComposer.THIS_PROGRAM;
    static final String THIS_MAPSET = "COTRTLI";
    static final String THIS_MAP = "CTRTLIA";
    static final String ADMIN_PROGRAM = ScreenComposer.ADMIN_PROGRAM;
    static final String ADMIN_TRANID = "CA00";
    static final String ADD_PROGRAM = "COTRTUPC";
    static final String ADD_TRANID = "CTTU";

    private final TransactionTypeList table;
    private final LegacyNavigation navigation;
    private final TypeMaintenanceGateway maintenance;
    private final Db2Messages db2Messages;
    private final PageReader pages;

    public ListTransactionTypes(TransactionTypeList table, SqlMessageFormatter formatter, LegacyNavigation navigation,
                                TypeMaintenanceGateway maintenance) {
        this.table = table;
        this.navigation = navigation;
        this.maintenance = maintenance;
        this.db2Messages = new Db2Messages(formatter);
        this.pages = new PageReader(table, db2Messages);
    }

    @BusinessRule({"BR-COTRTLIC-001", "BR-COTRTLIC-002", "BR-COTRTLIC-004", "BR-COTRTLIC-025", "BR-COTRTLIC-043"})
    public TypeListReply handle(TypeListRequest request) {
        Conversation c = restore(request);
        c = c.with(Aid.stored(request.key()));
        if (c.session().isPgmEnter() && !Alphanumeric.equal(c.session().fromProgram(), THIS_PROGRAM)
                || c.aid() == Aid.PFK03 && Alphanumeric.equal(c.session().fromTranid(), ADD_TRANID)) {
            c = c.with(ListState.initialized().atFirstPage()).with(c.session().withPgmEnter().withLastMap(THIS_MAP)).with(Aid.ENTER);
        }
        if (c.commareaLength() > 0 && Alphanumeric.equal(c.session().fromProgram(), THIS_PROGRAM)) {
            c = receiveAndEdit(c, request);
        }
        c = c.with(c.aid().accepted(c.state()));
        if (c.aid() == Aid.PFK03) {
            return exit(c.session());
        }
        if (c.aid() == Aid.PFK02 && Alphanumeric.equal(c.session().fromProgram(), THIS_PROGRAM)) {
            return openAddScreen(c.session());
        }
        if (c.aid() != Aid.PFK08) {
            c = c.with(c.state().withLastPageDisplayed(ListState.LAST_PAGE_NOT_SHOWN));
        }
        if (c.aid() == Aid.PFK10 && !confirmable(c)) {
            c = c.with(Aid.ENTER);
        }
        SqlOutcome priming = table.primingQuery();
        if (!priming.isSuccess()) {
            return primingFailure(c, priming);
        }
        return act(c, request.now());
    }

    /** 0000-MAIN up to YYYY-STORE-PFKEY: a first entry builds a fresh session; later entries restore both parts. */
    @BusinessRule("BR-COTRTLIC-001")
    private static Conversation restore(TypeListRequest request) {
        if (request.commareaLength() == 0) {
            SessionArea session = request.session().initialized().withFromTranid(THIS_TRANID).withFromProgram(THIS_PROGRAM)
                    .withUserType(SessionArea.USER_TYPE_ADMIN).withPgmEnter().withLastMap(THIS_MAP).withLastMapset(THIS_MAPSET);
            return Conversation.start(0, session, ListState.initialized().atFirstPage());
        }
        return Conversation.start(request.commareaLength(), request.session(), request.state());
    }

    /** 1000-RECEIVE-MAP: receive, then the edits in their legacy order, the count last. */
    @BusinessRule({"BR-COTRTLIC-010", "BR-COTRTLIC-011", "BR-COTRTLIC-012", "BR-COTRTLIC-013", "BR-COTRTLIC-022",
            "BR-COTRTLIC-023", "BR-COTRTLIC-031"})
    private Conversation receiveAndEdit(Conversation c, TypeListRequest request) {
        EditResult received = InputEdits.receive(c.edits(), request.screen());
        EditStep step = new EditStep(received, c.state(), c.message());
        step = InputEdits.editSelections(step);
        step = InputEdits.editDescFilter(step);
        step = InputEdits.editTypeFilter(step);
        Conversation edited = c.with(step);
        if (!InputEdits.needsCount(step.edits())) {
            return edited;
        }
        RowCount count = table.countMatching(CursorFilter.of(step.edits()));
        if (!count.outcome().isSuccess()) {
            edited = edited.with(edited.edits().withInputError());
            edited = db2Messages.formatIfOff(edited, "Error reading TRANSACTION_TYPE table ", count.outcome());
        }
        return edited.with(InputEdits.rejectFiltersWithoutRows(edited.editStep(), count.count()));
    }

    /** PF10 goes ahead only for a pending action on an unchanged screen; otherwise it is Enter. */
    @BusinessRule({"BR-COTRTLIC-025", "BR-COTRTLIC-026"})
    private static boolean confirmable(Conversation c) {
        EditResult e = c.edits();
        return (c.state().deleteRequested() || c.state().updateRequested())
                && e.typeFilterChanged() == Indicator.NO && e.descFilterChanged() == Indicator.NO
                && e.rowSelectionChanged() == Indicator.NO;
    }

    /** PF3: back to the caller, or to the admin menu when this program was the caller or none is known. */
    @BusinessRule("BR-COTRTLIC-005")
    private TypeListReply exit(SessionArea session) {
        String fromTranid = session.fromTranid();
        String fromProgram = session.fromProgram();
        boolean ownTranid = Alphanumeric.isLowValues(fromTranid) || Alphanumeric.isSpaces(fromTranid)
                || Alphanumeric.equal(fromTranid, THIS_TRANID);
        boolean ownProgram = Alphanumeric.isLowValues(fromProgram) || Alphanumeric.isSpaces(fromProgram)
                || Alphanumeric.equal(fromProgram, THIS_PROGRAM);
        String toProgram = ownProgram ? ADMIN_PROGRAM : fromProgram;
        SessionArea out = session.withToTranid(ownTranid ? ADMIN_TRANID : fromTranid).withToProgram(toProgram)
                .withFromTranid(THIS_TRANID).withFromProgram(THIS_PROGRAM).withUserType(SessionArea.USER_TYPE_ADMIN)
                .withPgmEnter().withLastMapset(THIS_MAPSET).withLastMap(THIS_MAP);
        return new TypeListReply.Transfer(navigation.exitTo(out.toProgram(), out));
    }

    @BusinessRule("BR-COTRTLIC-006")
    private TypeListReply openAddScreen(SessionArea session) {
        SessionArea out = session.withFromTranid(THIS_TRANID).withFromProgram(THIS_PROGRAM).withUserType(SessionArea.USER_TYPE_USER)
                .withPgmEnter().withLastMapset(THIS_MAPSET).withLastMap(THIS_MAP).withToProgram(ADD_PROGRAM);
        return new TypeListReply.Transfer(maintenance.openAddScreen(out));
    }

    /** 9998-PRIMING-QUERY failed: the formatted message goes out as plain text and the conversation ends. */
    @BusinessRule("BR-COTRTLIC-007")
    private TypeListReply primingFailure(Conversation c, SqlOutcome priming) {
        Conversation failed = db2Messages.format(c.withDb2Error(), "Db2 access failure. ", priming);
        return new TypeListReply.SendText(failed.longMessage().longText());
    }

    /** The EVALUATE TRUE of 0000-MAIN. */
    @BusinessRule({"BR-COTRTLIC-003", "BR-COTRTLIC-014", "BR-COTRTLIC-015", "BR-COTRTLIC-017", "BR-COTRTLIC-019",
            "BR-COTRTLIC-027", "BR-COTRTLIC-030", "BR-COTRTLIC-038"})
    private TypeListReply act(Conversation c, LocalDateTime now) {
        Aid aid = c.aid();
        EditResult e = c.edits();
        boolean fromHere = Alphanumeric.equal(c.session().fromProgram(), THIS_PROGRAM);
        boolean filtersOk = e.typeFilter() != FilterEdit.NOT_OK && e.descFilter() != FilterEdit.NOT_OK;
        String firstKey = c.state().firstTrCode();
        if (e.inputError()) {
            return send(filtersOk ? pages.readForward(c, firstKey) : c, now);
        }
        if (aid == Aid.PFK07 && c.state().isFirstPage()) {
            return send(pages.readForward(c, firstKey), now);
        }
        if (aid == Aid.PFK03 || c.session().isPgmReenter() && !fromHere) {
            Conversation fresh = reenter(c);
            return send(pages.readForward(fresh, fresh.state().firstTrCode()), now);
        }
        if (aid == Aid.PFK08 && c.state().nextPageExists()) {
            Conversation down = c.with(c.state().pageDown());
            down = pages.readForward(down, c.state().lastTrCode());
            return send(down.with(down.edits().withSelectionsCleared()), now);
        }
        if (aid == Aid.PFK07) {
            Conversation up = pages.readBackward(c.with(c.state().pageUp()), firstKey);
            return send(up.with(up.edits().withSelectionsCleared()), now);
        }
        if (aid == Aid.ENTER && e.deletesRequested() > 0 && fromHere) {
            return send(filtersOk ? pages.readForward(c, firstKey) : c, now);
        }
        if (aid == Aid.PFK10 && e.deletesRequested() > 0 && fromHere) {
            return confirmDelete(c, now);
        }
        if (aid == Aid.ENTER && e.updatesRequested() > 0 && fromHere) {
            return send(filtersOk ? pages.readForward(c, firstKey) : c, now);
        }
        if (aid == Aid.PFK10 && e.updatesRequested() > 0 && fromHere) {
            return confirmUpdate(c, now);
        }
        return send(pages.readForward(c, firstKey), now);
    }

    /**
     * INITIALIZE CARDDEMO-COMMAREA WS-THIS-PROGCOMMAREA WS-MISC-STORAGE and a fresh session; the read then starts
     * from the initialized first key (spaces), i.e. the top of the list.
     */
    @BusinessRule("BR-COTRTLIC-003")
    private static Conversation reenter(Conversation c) {
        SessionArea session = c.session().initialized().withFromTranid(THIS_TRANID).withFromProgram(THIS_PROGRAM)
                .withLastMap(THIS_MAP).withLastMapset(THIS_MAPSET).withUserType(SessionArea.USER_TYPE_ADMIN).withPgmEnter();
        return c.withMiscStorageInitialized().with(session).with(ListState.initialized().atFirstPage());
    }

    /** PF10 on a pending delete: 9300-DELETE-RECORD, the map, and on success a cleared session for the next task. */
    @BusinessRule({"BR-COTRTLIC-028", "BR-COTRTLIC-029"})
    private TypeListReply confirmDelete(Conversation start, LocalDateTime now) {
        String code = start.edits().rowCodesIn().get(start.edits().selected() - 1);
        SqlOutcome outcome = table.executeDelete(code);
        Conversation c = start;
        if (outcome.isSuccess()) {
            c = c.with(c.state().withDeleteFlag(Indicator.NO));
        } else if (outcome.sqlcode() == SqlOutcome.DELETE_RESTRICTED) {
            c = db2Messages.formatIfOff(c.with(c.state().withDeleteFlag(Indicator.YES)), "Please delete associated child records first:", outcome);
        } else {
            c = db2Messages.formatIfOff(c, "Delete failed with message:", outcome);
        }
        c = c.withDeleted(c.state().deleteSucceeded() ? Indicator.YES : Indicator.NO);
        ScreenComposer.Composed composed = ScreenComposer.compose(c, now);
        SessionArea session = c.session();
        ListState state = composed.state();
        if (c.deleted() == Indicator.YES) {
            session = session.initialized().withPgmEnter();
            state = ListState.initialized().atFirstPage();
        }
        return commonReturn(composed, session, state);
    }

    /** PF10 on a pending update: 9200-UPDATE-RECORD, then the page is read again from its first key. */
    @BusinessRule({"BR-COTRTLIC-033", "BR-COTRTLIC-034"})
    private TypeListReply confirmUpdate(Conversation start, LocalDateTime now) {
        int selected = start.edits().selected();
        String description = Alphanumeric.move(Alphanumeric.trim(start.edits().rowDescsIn().get(selected - 1)), ListRow.DESCRIPTION_LENGTH);
        SqlOutcome outcome = table.executeUpdate(new TransactionType(start.edits().rowCodesIn().get(selected - 1), description));
        Conversation c = start;
        if (outcome.isSuccess()) {
            c = c.with(c.state().withUpdateFlag(Indicator.NO));
        } else if (outcome.isNotFound()) {
            c = db2Messages.formatIfOff(c.with(c.state().withUpdateFlag(Indicator.YES)), "Record not found. Deleted by others ? ", outcome);
        } else if (outcome.sqlcode() == SqlOutcome.DEADLOCK) {
            c = c.with(c.state().withUpdateFlag(Indicator.YES));
            c = db2Messages.formatIfOff(c.with(c.edits().withInputError()), "Deadlock. Someone else updating ?", outcome);
        } else if (outcome.sqlcode() < 0) {
            c = db2Messages.formatIfOff(c.with(c.state().withUpdateFlag(Indicator.YES)), "Update failed with", outcome);
        }
        if (c.state().updateSucceeded()) {
            c = c.withUpdateCompleted();
        }
        return send(pages.readForward(c, c.state().firstTrCode()), now);
    }

    private static TypeListReply send(Conversation c, LocalDateTime now) {
        ScreenComposer.Composed composed = ScreenComposer.compose(c, now);
        return commonReturn(composed, c.session(), composed.state());
    }

    /** COMMON-RETURN: this program is recorded as the sender before RETURN TRANSID(CTLI). */
    @BusinessRule("BR-COTRTLIC-043")
    private static TypeListReply commonReturn(ScreenComposer.Composed composed, SessionArea session, ListState state) {
        SessionArea out = session.withFromTranid(THIS_TRANID).withFromProgram(THIS_PROGRAM).withLastMapset(THIS_MAPSET).withLastMap(THIS_MAP);
        return new TypeListReply.SendMap(composed.screen(), out, state);
    }
}
