package com.example.modernization.poc.cotrtlic;

import static com.example.modernization.poc.cotrtlic.CobolText.LOW;
import static com.example.modernization.poc.cotrtlic.CobolText.isAllLow;
import static com.example.modernization.poc.cotrtlic.CobolText.isAllSpaces;
import static com.example.modernization.poc.cotrtlic.CobolText.isLowOrSpaces;
import static com.example.modernization.poc.cotrtlic.CobolText.low;
import static com.example.modernization.poc.cotrtlic.CobolText.spaces;
import static com.example.modernization.poc.cotrtlic.CobolText.trim;
import static com.example.modernization.poc.cotrtlic.CobolText.x;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.common.ScreenExchange.Next;
import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.CursorResult;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.Filters;
import com.example.modernization.poc.cotrtlic.CotrtlicRepository.TypeRow;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.cobol.Pic;
import com.example.modernization.shared.record.CardDemoCommarea;
import com.example.modernization.shared.record.ScreenText;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * COTRTLIC (app/app-transaction-type-db2/cbl/COTRTLIC.cbl), CICS transaction CTLI: one
 * pseudo-conversational exchange of the transaction type list / delete / update screen.
 * Paragraph order and flag values follow the legacy program, defects included (see notes).
 */
@Service
public class Cotrtlic {

    static final String LIT_THISPGM = "COTRTLIC";
    static final String LIT_THISTRANID = "CTLI";
    static final String LIT_THISMAPSET = "COTRTLI";
    static final String LIT_THISMAP = "CTRTLIA";
    static final String LIT_ADMINPGM = "COADM01C";
    static final String LIT_ADMINTRANID = "CA00";
    static final String LIT_ADDTPGM = "COTRTUPC";
    static final String LIT_ADDTTRANID = "CTTU";
    static final String LIT_ASTERISK = "*";
    static final int MAX_SCREEN_LINES = 7;
    /** WS-DSNTIAC-MESG-LEN after INITIALIZE WS-MISC-STORAGE (its VALUE +720 is lost). */
    static final int DSNTIAC_MESG_LEN = 0;

    public static final String MSG_NO_RECORDS_FOUND = "No records found for this search condition.";
    public static final String MSG_NO_MORE_RECORDS = "No more pages for these search conditions";
    public static final String MSG_MORE_THAN_1_ACTION = "Please select only 1 action";
    public static final String MSG_INVALID_ACTION_CODE = "Action code selected is invalid";
    public static final String MSG_NO_CHANGES_DETECTED = "No change detected with respect to database values.";
    public static final String MSG_TYPE_FILTER = "TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER";
    public static final String MSG_NO_RECORDS_FOR_FILTERS = "No Records found for these filter conditions";
    public static final String MSG_NO_PREVIOUS_PAGES = "No previous pages to display";
    public static final String MSG_NO_MORE_PAGES = "No more pages to display";
    public static final String MSG_EXIT = "PF03 pressed. Exiting";

    public static final String INFO_REC_ACTIONS = "Type U to update, D to delete any record";
    public static final String INFO_DELETE = "Delete HIGHLIGHTED row ? Press F10 to confirm";
    public static final String INFO_UPDATE = "Update HIGHLIGHTED row. Press F10 to save";
    public static final String INFO_DELETE_SUCCESS = "HIGHLIGHTED row deleted.Hit Enter to continue";
    public static final String INFO_UPDATE_SUCCESS = "HIGHLIGHTED row was updated";

    private final CotrtlicRepository repository;
    private final Clock clock;
    private final CotrtlicDsntiac dsntiac;

    public Cotrtlic(CotrtlicRepository repository, Clock clock, CotrtlicDsntiac dsntiac) {
        this.repository = repository;
        this.clock = clock;
        this.dsntiac = dsntiac;
    }

    public Response handle(Request request) {
        return new Task(request).run();
    }

    /** YYYY-STORE-PFKEY (CSSTRPFY.cpy): PF13-PF24 act as PF1-PF12; an unknown AID maps to no key. */
    @BusinessRule("BR-COTRTLIC-002")
    public static Aid storePfKey(String eibaid) {
        if (eibaid == null) {
            return null;
        }
        String k = eibaid.trim().toUpperCase();
        if (k.matches("PF\\d{1,2}")) {
            int n = Integer.parseInt(k.substring(2));
            if (n >= 13 && n <= 24) {
                n -= 12;
            }
            k = "PF" + n;
        }
        for (Aid a : Aid.values()) {
            if (a.name().equals(k)) {
                return a;
            }
        }
        return null;
    }

    /**
     * Info line centring of 2500-SETUP-MESSAGE (COTRTLIC.cbl:1562-1571): len = LENGTH(TRIM(info)),
     * mid = (45 - len) / 2 + 1 truncated into 9(3), MOVE info(1:len) TO out(mid:len).
     */
    @BusinessRule("BR-COTRTLIC-035")
    static String centre(String info45) {
        int len = trim(info45).length();
        int mid = (int) ((45 - len) / 2.0 + 1);
        String out = spaces(45);
        if (len == 0) {
            return out;
        }
        return out.substring(0, mid - 1) + info45.substring(0, len) + out.substring(mid - 1 + len);
    }

    /** WS-MISC-STORAGE after INITIALIZE (COTRTLIC.cbl:84-322, CSDB2RWY.cpy). */
    private static final class Ws {
        char inputFlag = ' ';
        char editTypeFlag = ' ';
        char editDescFlag = ' ';
        char typeFilterChanged = ' ';
        char descFilterChanged = ' ';
        char deleteStatus = ' ';
        char updateStatus = ' ';
        char rowSelectionChanged = ' ';
        char badSelectionAction = ' ';
        char arrayDescriptionFlgs = ' ';
        char dataChangedFlag = ' ';
        String editVariableName = spaces(25);
        char alphanumFlags = ' ';
        long recordsCount;
        final String[] rowCodeIn = filled(spaces(2));
        final String[] rowDescIn = filled(spaces(50));
        final char[] editSelect = blankChars();
        final char[] selectError = blankChars();
        int iSelected;
        int actionsRequested;
        int deletesRequested;
        int updatesRequested;
        int noActionsSelected;
        int validActionsSelected;
        char protectSelectRows = ' ';
        String longMsg = spaces(800);
        String infoMsg = spaces(45);
        String returnMsg = spaces(75);
        String startKey = spaces(2);
        String typeCdFilter = spaces(2);
        String typeDescFilter = spaces(52);
        String dispSqlcode = spaces(5);
        char db2ProcessingFlag = ' ';
        String db2CurrentAction = spaces(72);
        String dsntiacFmtdText = spaces(720);
        String inTypeCd = spaces(2);
        String inTypeDesc = spaces(50);
        int rowNumber;
        boolean readLoopExit;

        private static String[] filled(String v) {
            String[] a = new String[MAX_SCREEN_LINES + 1];
            Arrays.fill(a, v);
            return a;
        }

        private static char[] blankChars() {
            char[] c = new char[MAX_SCREEN_LINES + 1];
            Arrays.fill(c, ' ');
            return c;
        }

        boolean inputError() {
            return inputFlag == '1';
        }

        boolean returnMsgOff() {
            return isAllSpaces(returnMsg);
        }

        boolean noInfoMessage() {
            return isLowOrSpaces(infoMsg);
        }

        boolean onlyOneValidAction() {
            return validActionsSelected == 1;
        }

        boolean moreThanOneAction() {
            return actionsRequested >= 2 && actionsRequested <= 7;
        }

        boolean rowDescriptionIsValid() {
            return arrayDescriptionFlgs == LOW || arrayDescriptionFlgs == ' ';
        }

        boolean db2Error() {
            return db2ProcessingFlag == '1';
        }
    }

    /** One CICS task: the working storage lives only for the duration of the exchange. */
    private final class Task {
        private final Request request;
        private final boolean eibcalenZero;
        private CardDemoCommarea commarea;
        private CotrtlicState state;
        private Ws ws = new Ws();
        private Aid aid;
        private final CotrtlicMap map = new CotrtlicMap();

        Task(Request request) {
            this.request = request;
            this.eibcalenZero = request.firstEntry();
        }

        @BusinessRule("BR-COTRTLIC-001")
        @BusinessRule("BR-COTRTLIC-005")
        @BusinessRule("BR-COTRTLIC-039")
        @BusinessRule("BR-COTRTLIC-040")
        Response run() {
            ws.returnMsg = spaces(75);
            if (eibcalenZero) {
                commarea = new CardDemoCommarea();
                state = CotrtlicState.initialized();
                commarea.fromTranid = LIT_THISTRANID;
                commarea.fromProgram = LIT_THISPGM;
                commarea.userType = CardDemoCommarea.USER_TYPE_ADMIN;
                commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
                commarea.lastMap = LIT_THISMAP;
                commarea.lastMapset = LIT_THISMAPSET;
                state.screenNum = 1;
                state.lastPageDisplayed = 9;
            } else {
                commarea = request.commarea() == null ? new CardDemoCommarea() : request.commarea().copy();
                state = request.programState() instanceof CotrtlicState s ? s.copy() : CotrtlicState.initialized();
            }

            aid = request.aid();

            if ((commarea.pgmContext == CardDemoCommarea.PGM_ENTER && !fromProgramIs(LIT_THISPGM))
                    || (aid == Aid.PF3 && eq(commarea.fromTranid, LIT_ADDTTRANID, 4))) {
                state = CotrtlicState.initialized();
                commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
                aid = Aid.ENTER;
                commarea.lastMap = LIT_THISMAP;
                state.screenNum = 1;
                state.lastPageDisplayed = 9;
            }

            if (!eibcalenZero && fromProgramIs(LIT_THISPGM)) {
                receiveMap();
            }

            validateAid();

            if (aid == Aid.PF3) {
                return exitToCaller();
            }
            if (aid == Aid.PF2 && fromProgramIs(LIT_THISPGM)) {
                return transferToAdd();
            }

            if (aid != Aid.PF8) {
                state.lastPageDisplayed = 9;
            }
            confirmF10OrTreatAsEnter();

            primingQuery();
            if (ws.db2Error()) {
                return sendLongText();
            }

            mainEvaluate();
            return commonReturn();
        }

        private boolean fromProgramIs(String program) {
            return eq(commarea.fromProgram, program, 8);
        }

        /** PF key validity check (COTRTLIC.cbl:574-587). */
        @BusinessRule("BR-COTRTLIC-002")
        @BusinessRule("BR-COTRTLIC-024")
        private void validateAid() {
            boolean valid = aid == Aid.ENTER || aid == Aid.PF2 || aid == Aid.PF3 || aid == Aid.PF7
                    || aid == Aid.PF8
                    || (aid == Aid.PF10 && "Y".equals(state.deleteFlag))
                    || (aid == Aid.PF10 && "Y".equals(state.updateFlag));
            if (!valid) {
                aid = Aid.ENTER;
            }
        }

        /** F3: SYNCPOINT and XCTL to the caller, or to the admin menu (COTRTLIC.cbl:591-625). */
        @BusinessRule("BR-COTRTLIC-003")
        @BusinessRule("BR-COTRTLIC-039")
        private Response exitToCaller() {
            if (isLowOrSpaces(commarea.fromTranid) || eq(commarea.fromTranid, LIT_THISTRANID, 4)) {
                commarea.toTranid = LIT_ADMINTRANID;
            } else {
                commarea.toTranid = commarea.fromTranid;
            }
            if (isLowOrSpaces(commarea.fromProgram) || fromProgramIs(LIT_THISPGM)) {
                commarea.toProgram = LIT_ADMINPGM;
            } else {
                commarea.toProgram = commarea.fromProgram;
            }
            commarea.fromTranid = LIT_THISTRANID;
            commarea.fromProgram = LIT_THISPGM;
            commarea.userType = CardDemoCommarea.USER_TYPE_ADMIN;
            commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
            commarea.lastMapset = LIT_THISMAPSET;
            commarea.lastMap = LIT_THISMAP;
            return Response.xctl(commarea.toProgram, commarea);
        }

        /** F2: XCTL to the add/edit program COTRTUPC (COTRTLIC.cbl:630-652). */
        @BusinessRule("BR-COTRTLIC-004")
        private Response transferToAdd() {
            commarea.fromTranid = LIT_THISTRANID;
            commarea.fromProgram = LIT_THISPGM;
            commarea.userType = CardDemoCommarea.USER_TYPE_USER;
            commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
            commarea.lastMapset = LIT_THISMAPSET;
            commarea.lastMap = LIT_THISMAP;
            commarea.toProgram = LIT_ADDTPGM;
            ws.returnMsg = x(MSG_EXIT, 75);
            return Response.xctl(LIT_ADDTPGM, commarea);
        }

        /** F10 is honoured only if nothing changed since the prompt (COTRTLIC.cbl:666-678). */
        @BusinessRule("BR-COTRTLIC-008")
        @BusinessRule("BR-COTRTLIC-010")
        @BusinessRule("BR-COTRTLIC-024")
        private void confirmF10OrTreatAsEnter() {
            if (aid == Aid.PF10) {
                boolean pending = "Y".equals(state.deleteFlag) || "Y".equals(state.updateFlag);
                if (!(pending && ws.typeFilterChanged == LOW && ws.descFilterChanged == LOW
                        && ws.rowSelectionChanged == LOW)) {
                    aid = Aid.ENTER;
                }
            }
        }

        /** 9998-PRIMING-QUERY (CSDB2RPY.cpy:21-48). */
        @BusinessRule("BR-COTRTLIC-006")
        private void primingQuery() {
            int sqlcode = repository.primingQuery();
            ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);
            if (sqlcode != 0) {
                ws.db2ProcessingFlag = '1';
                ws.db2CurrentAction = x("Db2 access failure. ", 72);
                formatDb2Message(sqlcode);
            }
        }

        /** SEND-LONG-TEXT: SEND TEXT of the 800-byte message, then RETURN without TRANSID. */
        @BusinessRule("BR-COTRTLIC-006")
        private Response sendLongText() {
            return new Response(Next.RETURN_END, null, null, Map.of(), null, null, null, ws.longMsg);
        }

        /** Main EVALUATE (COTRTLIC.cbl:698-896). */
        @BusinessRule("BR-COTRTLIC-015")
        @BusinessRule("BR-COTRTLIC-016")
        @BusinessRule("BR-COTRTLIC-018")
        @BusinessRule("BR-COTRTLIC-022")
        @BusinessRule("BR-COTRTLIC-023")
        @BusinessRule("BR-COTRTLIC-026")
        @BusinessRule("BR-COTRTLIC-028")
        private void mainEvaluate() {
            boolean fromSelf = fromProgramIs(LIT_THISPGM);
            if (ws.inputError()) {
                ws.startKey = state.firstTrCode;
                if (ws.editTypeFlag != '0' && ws.editDescFlag != '0') {
                    readForward();
                }
                sendMap();
            } else if (aid == Aid.PF7 && state.screenNum == 1) {
                ws.startKey = state.firstTrCode;
                readForward();
                sendMap();
            } else if (aid == Aid.PF3
                    || (commarea.pgmContext == CardDemoCommarea.PGM_REENTER && !fromSelf)) {
                commarea = new CardDemoCommarea();
                state = CotrtlicState.initialized();
                ws = new Ws();
                commarea.fromTranid = LIT_THISTRANID;
                commarea.fromProgram = LIT_THISPGM;
                commarea.lastMap = LIT_THISMAP;
                commarea.lastMapset = LIT_THISMAPSET;
                commarea.userType = CardDemoCommarea.USER_TYPE_ADMIN;
                commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
                state.screenNum = 1;
                state.lastPageDisplayed = 9;
                ws.startKey = state.firstTrCode;
                readForward();
                sendMap();
            } else if (aid == Aid.PF8 && "Y".equals(state.nextPageInd)) {
                ws.startKey = state.lastTrCode;
                state.screenNum = (state.screenNum + 1) % 10;
                readForward();
                Arrays.fill(ws.editSelect, ' ');
                sendMap();
            } else if (aid == Aid.PF7 && state.screenNum != 1) {
                ws.startKey = state.firstTrCode;
                state.screenNum = Math.abs(state.screenNum - 1) % 10;
                readBackwards();
                Arrays.fill(ws.editSelect, ' ');
                sendMap();
            } else if (aid == Aid.ENTER && ws.deletesRequested > 0 && fromSelf) {
                rereadIfFiltersOk();
                sendMap();
            } else if (aid == Aid.PF10 && ws.deletesRequested > 0 && fromSelf) {
                deleteRecord();
                ws.deleteStatus = isAllLow(state.deleteFlag) ? 'Y' : LOW;
                sendMap();
                if (ws.deleteStatus == 'Y') {
                    commarea = new CardDemoCommarea();
                    state = CotrtlicState.initialized();
                    ws = new Ws();
                    commarea.pgmContext = CardDemoCommarea.PGM_ENTER;
                    state.screenNum = 1;
                    state.lastPageDisplayed = 9;
                }
            } else if (aid == Aid.ENTER && ws.updatesRequested > 0 && fromSelf) {
                rereadIfFiltersOk();
                sendMap();
            } else if (aid == Aid.PF10 && ws.updatesRequested > 0 && fromSelf) {
                updateRecord();
                if (isAllLow(state.updateFlag)) {
                    ws.updateStatus = 'Y';
                }
                ws.startKey = state.firstTrCode;
                readForward();
                sendMap();
            } else {
                ws.startKey = state.firstTrCode;
                readForward();
                sendMap();
            }
        }

        private void rereadIfFiltersOk() {
            ws.startKey = state.firstTrCode;
            if (ws.editTypeFlag != '0' && ws.editDescFlag != '0') {
                readForward();
            }
        }

        /** COMMON-RETURN: RETURN TRANSID(CTLI) with the 2000-byte COMMAREA (COTRTLIC.cbl:899-915). */
        @BusinessRule("BR-COTRTLIC-040")
        private Response commonReturn() {
            commarea.fromTranid = LIT_THISTRANID;
            commarea.fromProgram = LIT_THISPGM;
            commarea.lastMapset = LIT_THISMAPSET;
            commarea.lastMap = LIT_THISMAP;
            return Response.returnTransid(LIT_THISTRANID, map.render(), commarea, state.copy());
        }

        // ------------------------------------------------------------------ 1000-RECEIVE-MAP

        /** 1100-RECEIVE-SCREEN (COTRTLIC.cbl:930-954). Clear/PA keys give MAPFAIL: input stays LOW-VALUES. */
        @BusinessRule("BR-COTRTLIC-002")
        @BusinessRule("BR-COTRTLIC-029")
        private void receiveMap() {
            boolean mapfail = aid == Aid.CLEAR || aid == Aid.PA1 || aid == Aid.PA2;
            ws.inTypeCd = fieldIn("TRTYPE", 2, mapfail);
            ws.inTypeDesc = fieldIn("TRDESC", 50, mapfail);
            for (int i = 1; i <= MAX_SCREEN_LINES; i++) {
                ws.editSelect[i] = fieldIn("TRTSEL" + i, 1, mapfail).charAt(0);
                ws.rowCodeIn[i] = fieldIn("TRTTYP" + i, 2, mapfail);
                String d = fieldIn("TRTYPD" + i, 50, mapfail);
                ws.rowDescIn[i] = low(50);
                if (!(d.equals(x(LIT_ASTERISK, 50)) || isAllSpaces(d))) {
                    ws.rowDescIn[i] = x(trim(d), 50);
                }
            }
            editInputs();
        }

        private String fieldIn(String name, int width, boolean mapfail) {
            Map<String, String> f = request.fields();
            String v = mapfail || f == null ? null : f.get(name);
            return v == null ? low(width) : x(v, width);
        }

        /** 1200-EDIT-INPUTS: rows, then description filter, then type filter, then cross edits. */
        @BusinessRule("BR-COTRTLIC-021")
        private void editInputs() {
            ws.inputFlag = '0';
            ws.protectSelectRows = '0';
            editArray();
            editDescFilter();
            editTypeFilter();
            crossEdits();
        }

        /** 1210-EDIT-ARRAY (COTRTLIC.cbl:982-1053). */
        @BusinessRule("BR-COTRTLIC-019")
        @BusinessRule("BR-COTRTLIC-020")
        @BusinessRule("BR-COTRTLIC-021")
        @BusinessRule("BR-COTRTLIC-024")
        @BusinessRule("BR-COTRTLIC-041")
        private void editArray() {
            ws.actionsRequested = 0;
            ws.noActionsSelected = 0;
            ws.deletesRequested = 0;
            ws.updatesRequested = 0;
            ws.validActionsSelected = 0;

            if (ws.typeFilterChanged == 'Y' || ws.descFilterChanged == 'Y') {
                Arrays.fill(ws.editSelect, ' ');
                return;
            }
            for (int i = 1; i <= MAX_SCREEN_LINES; i++) {
                char c = ws.editSelect[i];
                if (c == ' ' || c == LOW) {
                    ws.noActionsSelected++;
                }
                if (c == 'D') {
                    ws.deletesRequested++;
                }
                if (c == 'U') {
                    ws.updatesRequested++;
                }
            }
            ws.actionsRequested = MAX_SCREEN_LINES - ws.noActionsSelected;
            ws.validActionsSelected = ws.deletesRequested + ws.updatesRequested;

            ws.iSelected = 0;
            ws.badSelectionAction = LOW;
            for (int i = MAX_SCREEN_LINES; i != 0; i--) {
                char c = ws.editSelect[i];
                if (c == 'D' || c == 'U') {
                    ws.iSelected = i;
                    if (ws.moreThanOneAction()) {
                        ws.selectError[i] = '1';
                        ws.badSelectionAction = 'Y';
                    }
                    if (c == 'U') {
                        editArrayDesc(i);
                    }
                } else if (c == ' ' || c == LOW) {
                    continue;
                } else {
                    ws.inputFlag = '1';
                    ws.selectError[i] = '1';
                    ws.badSelectionAction = 'Y';
                    ws.returnMsg = x(MSG_INVALID_ACTION_CODE, 75);
                }
            }

            if (ws.iSelected == state.rowSelected) {
                ws.rowSelectionChanged = LOW;
            } else {
                ws.rowSelectionChanged = 'Y';
                state.rowSelected = ws.iSelected;
            }

            if (ws.moreThanOneAction()) {
                ws.inputFlag = '1';
                ws.returnMsg = x(MSG_MORE_THAN_1_ACTION, 75);
            }
        }

        /** 1211-EDIT-ARRAY-DESC (COTRTLIC.cbl:1060-1090). */
        @BusinessRule("BR-COTRTLIC-029")
        @BusinessRule("BR-COTRTLIC-030")
        private void editArrayDesc(int i) {
            ws.dataChangedFlag = '0';
            String in = trim(ws.rowDescIn[i]);
            String old = trim(state.rowDesc[i - 1]);
            if (CobolText.upper(in).equals(CobolText.upper(old)) && in.length() == old.length()) {
                ws.returnMsg = x(MSG_NO_CHANGES_DETECTED, 75);
                return;
            }
            ws.dataChangedFlag = '1';
            ws.arrayDescriptionFlgs = '0';
            ws.editVariableName = x("Transaction Desc", 25);
            editAlphanumRequired(ws.rowDescIn[i], 50);
            ws.arrayDescriptionFlgs = ws.alphanumFlags;
        }

        /** 1240-EDIT-ALPHANUM-REQD (COTRTLIC.cbl:1181-1234). */
        @BusinessRule("BR-COTRTLIC-029")
        private void editAlphanumRequired(String value, int length) {
            ws.alphanumFlags = '0';
            String v = x(value, 256).substring(0, length);
            if (isAllLow(v) || isAllSpaces(v) || trim(v).isEmpty()) {
                ws.inputFlag = '1';
                ws.alphanumFlags = 'B';
                if (ws.returnMsgOff()) {
                    ws.returnMsg = x(trim(ws.editVariableName) + " must be supplied.", 75);
                }
                return;
            }
            String converted = v.replaceAll("[A-Za-z0-9]", " ");
            if (!trim(converted).isEmpty()) {
                ws.inputFlag = '1';
                ws.alphanumFlags = '0';
                if (ws.returnMsgOff()) {
                    ws.returnMsg = x(trim(ws.editVariableName) + " can have numbers or alphabets only.", 75);
                }
                return;
            }
            ws.alphanumFlags = LOW;
        }

        /** 1220-EDIT-TYPECD and 1220-EDIT-TYPECD-EXIT (COTRTLIC.cbl:1096-1140). */
        @BusinessRule("BR-COTRTLIC-007")
        @BusinessRule("BR-COTRTLIC-008")
        @BusinessRule("BR-COTRTLIC-021")
        private void editTypeFilter() {
            ws.editTypeFlag = ' ';
            String in = ws.inTypeCd;
            if (isAllLow(in) || isAllSpaces(in) || in.equals("00")) {
                ws.editTypeFlag = ' ';
                ws.typeCdFilter = "00";
            } else if (!CobolText.isNumeric(in)) {
                ws.inputFlag = '1';
                ws.editTypeFlag = '0';
                ws.protectSelectRows = '1';
                ws.returnMsg = x(MSG_TYPE_FILTER, 75);
            } else {
                ws.typeCdFilter = in;
                ws.editTypeFlag = '1';
            }

            String ca = state.typeCd;
            if (in.equals(ca)
                    || (ws.editTypeFlag == ' ' && (ca.equals("00") || isAllLow(ca) || isAllSpaces(ca)))) {
                ws.typeFilterChanged = LOW;
            } else {
                state.initializePaging();
                state.typeCd = in;
                ws.typeFilterChanged = 'Y';
            }
        }

        /** 1230-EDIT-DESC and 1230-EDIT-DESC-EXIT (COTRTLIC.cbl:1142-1178). */
        @BusinessRule("BR-COTRTLIC-009")
        @BusinessRule("BR-COTRTLIC-010")
        private void editDescFilter() {
            ws.editDescFlag = ' ';
            String in = ws.inTypeDesc;
            if (!(isAllLow(in) || isAllSpaces(in))) {
                ws.editDescFlag = '1';
                ws.typeDescFilter = CobolText.overlay(ws.typeDescFilter, "%" + trim(in) + "%");
            }

            String ca = state.typeDesc;
            if (in.equals(ca) || (ws.editDescFlag == ' ' && (isAllLow(ca) || isAllSpaces(ca)))) {
                ws.descFilterChanged = LOW;
            } else {
                state.initializePaging();
                state.typeDesc = in;
                ws.descFilterChanged = 'Y';
            }
        }

        /** 1290-CROSS-EDITS (COTRTLIC.cbl:1239-1268). */
        @BusinessRule("BR-COTRTLIC-011")
        @BusinessRule("BR-COTRTLIC-012")
        @BusinessRule("BR-COTRTLIC-021")
        private void crossEdits() {
            if (!(ws.editTypeFlag == '1' || ws.editDescFlag == '1')) {
                return;
            }
            checkFilters();
            if (ws.recordsCount == 0) {
                ws.inputFlag = '1';
                if (ws.editTypeFlag == '1') {
                    ws.editTypeFlag = '0';
                }
                if (ws.editDescFlag == '1') {
                    ws.editDescFlag = '0';
                }
                ws.protectSelectRows = '1';
                ws.returnMsg = x(MSG_NO_RECORDS_FOR_FILTERS, 75);
            }
        }

        /** 9100-CHECK-FILTERS: COUNT(1) into S9(4) COMP-3 (COTRTLIC.cbl:1801-1833). */
        @BusinessRule("BR-COTRTLIC-011")
        @BusinessRule("BR-COTRTLIC-012")
        private void checkFilters() {
            CotrtlicRepository.CountResult r = repository.countWithFilters(filters());
            int sqlcode = r.sqlcode();
            if (sqlcode == 0 && r.count() > 9999) {
                sqlcode = -304;
            }
            ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);
            if (sqlcode == 0) {
                ws.recordsCount = r.count();
                return;
            }
            ws.inputFlag = '1';
            if (ws.returnMsgOff()) {
                ws.db2CurrentAction = x("Error reading TRANSACTION_TYPE table ", 72);
                formatDb2Message(sqlcode);
            }
        }

        private Filters filters() {
            return new Filters(String.valueOf(ws.editTypeFlag), ws.typeCdFilter,
                    String.valueOf(ws.editDescFlag), ws.typeDescFilter);
        }

        // ------------------------------------------------------------------ 8000 / 8100 reads

        /** 8000-READ-FORWARD with look-ahead, 9400 open and 9450 close (COTRTLIC.cbl:1603-1723, 1942-1992). */
        @BusinessRule("BR-COTRTLIC-013")
        @BusinessRule("BR-COTRTLIC-014")
        @BusinessRule("BR-COTRTLIC-015")
        @BusinessRule("BR-COTRTLIC-018")
        @BusinessRule("BR-COTRTLIC-034")
        @BusinessRule("BR-COTRTLIC-037")
        private void readForward() {
            clearRows();
            CursorResult cursor = repository.readForward(ws.startKey, filters(), MAX_SCREEN_LINES + 1);

            ws.dispSqlcode = CobolText.dispSqlcode(cursor.openSqlcode());
            if (cursor.openSqlcode() != 0) {
                ws.db2ProcessingFlag = '1';
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("C-TR-TYPE-FORWARD Open", 72);
                    formatDb2Message(cursor.openSqlcode());
                }
                return;
            }

            ws.rowNumber = 0;
            state.nextPageInd = "Y";
            ws.readLoopExit = false;
            int fetch = 0;
            while (!ws.readLoopExit) {
                String dclType = spaces(2);
                String dclDesc = spaces(50);
                int sqlcode = cursor.fetchSqlcode(fetch);
                if (sqlcode == 0) {
                    TypeRow row = cursor.rows().get(fetch);
                    dclType = x(row.trType(), 2);
                    dclDesc = x(row.trDescription(), 50);
                }
                fetch++;
                ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);

                if (sqlcode == 0) {
                    ws.rowNumber++;
                    state.rowCode[ws.rowNumber - 1] = dclType;
                    state.rowDesc[ws.rowNumber - 1] = dclDesc;
                    if (ws.rowNumber == 1) {
                        state.firstTrCode = dclType;
                        if (state.screenNum == 0) {
                            state.screenNum++;
                        }
                    }
                    if (ws.rowNumber == MAX_SCREEN_LINES) {
                        ws.readLoopExit = true;
                        state.lastTrCode = dclType;
                        int ahead = cursor.fetchSqlcode(fetch);
                        ws.dispSqlcode = CobolText.dispSqlcode(ahead);
                        if (ahead == 0) {
                            state.nextPageInd = "Y";
                            state.lastTrCode = x(cursor.rows().get(fetch).trType(), 2);
                        } else if (ahead == 100) {
                            state.nextPageInd = low(1);
                            if (ws.returnMsgOff() && aid == Aid.PF8) {
                                ws.returnMsg = x(MSG_NO_MORE_RECORDS, 75);
                            }
                        } else {
                            ws.readLoopExit = true;
                            if (ws.returnMsgOff()) {
                                ws.db2CurrentAction = x("C-TR-TYPE-FORWARD fetch", 72);
                                formatDb2Message(ahead);
                            }
                        }
                    }
                } else if (sqlcode == 100) {
                    ws.readLoopExit = true;
                    state.nextPageInd = low(1);
                    state.lastTrCode = dclType;
                    if (ws.returnMsgOff() && aid == Aid.PF8) {
                        ws.returnMsg = x(MSG_NO_MORE_RECORDS, 75);
                    }
                    if (state.screenNum == 1 && ws.rowNumber == 0) {
                        ws.returnMsg = x(MSG_NO_RECORDS_FOUND, 75);
                    }
                } else {
                    ws.readLoopExit = true;
                    ws.db2ProcessingFlag = '1';
                    if (ws.returnMsgOff()) {
                        ws.db2CurrentAction = x("C-TR-TYPE-FORWARD close", 72);
                        formatDb2Message(sqlcode);
                    }
                }
            }

            ws.dispSqlcode = CobolText.dispSqlcode(cursor.closeSqlcode());
            if (cursor.closeSqlcode() != 0) {
                ws.db2ProcessingFlag = '1';
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("C-TR-TYPE-FORWARD close", 72);
                    formatDb2Message(cursor.closeSqlcode());
                }
            }
        }

        /** 8100-READ-BACKWARDS, 9500 open (result not checked) and 9550 close (COTRTLIC.cbl:1727-1799). */
        @BusinessRule("BR-COTRTLIC-016")
        @BusinessRule("BR-COTRTLIC-017")
        private void readBackwards() {
            clearRows();
            state.lastTrCode = state.firstTrCode;
            ws.rowNumber = MAX_SCREEN_LINES;
            state.nextPageInd = "Y";
            ws.readLoopExit = false;

            CursorResult cursor = repository.readBackward(ws.startKey, filters(), MAX_SCREEN_LINES);
            ws.dispSqlcode = CobolText.dispSqlcode(cursor.openSqlcode());
            if (cursor.openSqlcode() != 0) {
                ws.db2ProcessingFlag = '1';
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("C-TR-TYPE-BACKWARD Open", 72);
                    formatDb2Message(cursor.openSqlcode());
                }
            }

            int fetch = 0;
            while (!ws.readLoopExit) {
                int sqlcode = cursor.fetchSqlcode(fetch);
                ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);
                if (sqlcode == 0) {
                    TypeRow row = cursor.rows().get(fetch);
                    String dclType = x(row.trType(), 2);
                    state.rowCode[ws.rowNumber - 1] = dclType;
                    state.rowDesc[ws.rowNumber - 1] = x(row.trDescription(), 50);
                    ws.rowNumber--;
                    if (ws.rowNumber == 0) {
                        ws.readLoopExit = true;
                        state.firstTrCode = dclType;
                    }
                } else {
                    ws.readLoopExit = true;
                    ws.db2ProcessingFlag = '1';
                    if (ws.returnMsgOff()) {
                        ws.db2CurrentAction = x("Error on fetch Cursor C-TR-TYPE-BACKWARD", 72);
                        formatDb2Message(sqlcode);
                    }
                }
                fetch++;
            }

            ws.dispSqlcode = CobolText.dispSqlcode(cursor.closeSqlcode());
            if (cursor.closeSqlcode() != 0) {
                ws.db2ProcessingFlag = '1';
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("C-TR-TYPE-BACKWARD close", 72);
                    formatDb2Message(cursor.closeSqlcode());
                }
            }
        }

        private void clearRows() {
            for (int i = 0; i < MAX_SCREEN_LINES; i++) {
                state.rowCode[i] = low(2);
                state.rowDesc[i] = low(50);
            }
        }

        // ------------------------------------------------------------------ 9200 / 9300

        /** 9200-UPDATE-RECORD: description length is always 50 (COTRTLIC.cbl:1837-1890). */
        @BusinessRule("BR-COTRTLIC-030")
        @BusinessRule("BR-COTRTLIC-031")
        @BusinessRule("BR-COTRTLIC-032")
        private void updateRecord() {
            String type = ws.rowCodeIn[ws.iSelected];
            String text = x(trim(ws.rowDescIn[ws.iSelected]), 50);
            int sqlcode = repository.updateDescription(type, text);
            ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);
            if (sqlcode == 0) {
                state.updateFlag = low(1);
                if (ws.noInfoMessage()) {
                    ws.infoMsg = x(INFO_UPDATE_SUCCESS, 45);
                }
            } else if (sqlcode == 100) {
                state.updateFlag = "Y";
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("Record not found. Deleted by others ? ", 72);
                    formatDb2Message(sqlcode);
                }
            } else if (sqlcode == -911) {
                state.updateFlag = "Y";
                ws.inputFlag = '1';
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("Deadlock. Someone else updating ?", 72);
                    formatDb2Message(sqlcode);
                }
            } else if (sqlcode < 0) {
                state.updateFlag = "Y";
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("Update failed with", 72);
                    formatDb2Message(sqlcode);
                }
            }
        }

        /** 9300-DELETE-RECORD (COTRTLIC.cbl:1896-1936). */
        @BusinessRule("BR-COTRTLIC-025")
        @BusinessRule("BR-COTRTLIC-027")
        private void deleteRecord() {
            int sqlcode = repository.delete(ws.rowCodeIn[ws.iSelected]);
            ws.dispSqlcode = CobolText.dispSqlcode(sqlcode);
            if (sqlcode == 0) {
                state.deleteFlag = low(1);
                if (ws.noInfoMessage()) {
                    ws.infoMsg = x(INFO_DELETE_SUCCESS, 45);
                }
            } else if (sqlcode == -532) {
                state.deleteFlag = "Y";
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("Please delete associated child records first:", 72);
                    formatDb2Message(sqlcode);
                }
            } else {
                if (ws.returnMsgOff()) {
                    ws.db2CurrentAction = x("Delete failed with message:", 72);
                    formatDb2Message(sqlcode);
                }
            }
        }

        /** 9999-FORMAT-DB2-MESSAGE (CSDB2RPY.cpy:53-89). */
        @BusinessRule("BR-COTRTLIC-036")
        private void formatDb2Message(int sqlcode) {
            CotrtlicDsntiac.Result r = dsntiac.format(sqlcode, DSNTIAC_MESG_LEN);
            if (r.formattedText() != null) {
                ws.dsntiacFmtdText = x(r.formattedText(), 720);
            }
            int errCd = Math.abs(r.returnCode()) % 100;
            if (errCd != 0) {
                ws.dsntiacFmtdText = x("DSNTIAC CD" + Pic.nine(errCd, 2), 720);
            }
            ws.longMsg = CobolText.overlay(ws.longMsg,
                    trim(ws.db2CurrentAction) + " SQLCODE:" + ws.dispSqlcode + " " + ws.dsntiacFmtdText);
            ws.returnMsg = ws.longMsg.substring(0, 75);
        }

        // ------------------------------------------------------------------ 2000-SEND-MAP

        private void sendMap() {
            screenInit();
            setupArrayAttributes();
            screenArrayInit();
            setupScreenAttributes();
            setupMessage();
        }

        /** 2100-SCREEN-INIT (COTRTLIC.cbl:1293-1323). */
        @BusinessRule("BR-COTRTLIC-038")
        private void screenInit() {
            map.lowValues();
            LocalDateTime now = LocalDateTime.now(clock);
            map.put("TITLE01", ScreenText.TITLE01);
            map.put("TITLE02", ScreenText.TITLE02);
            map.put("TRNNAME", LIT_THISTRANID);
            map.put("PGMNAME", LIT_THISPGM);
            map.put("CURDATE", Pic.nine(now.getMonthValue(), 2) + "/" + Pic.nine(now.getDayOfMonth(), 2) + "/"
                    + Pic.nine(now.getYear() % 100, 2));
            map.put("CURTIME", Pic.nine(now.getHour(), 2) + ":" + Pic.nine(now.getMinute(), 2) + ":"
                    + Pic.nine(now.getSecond(), 2));
            map.put("PAGENO", x(Integer.toString(state.screenNum), 3));
            ws.infoMsg = spaces(45);
            map.put("INFOMSG", ws.infoMsg);
            map.colour("INFOMSG", CotrtlicMap.DARK);
        }

        /** 2200-SETUP-ARRAY-ATTRIBS (COTRTLIC.cbl:1329-1374). */
        @BusinessRule("BR-COTRTLIC-019")
        @BusinessRule("BR-COTRTLIC-020")
        @BusinessRule("BR-COTRTLIC-023")
        @BusinessRule("BR-COTRTLIC-028")
        private void setupArrayAttributes() {
            for (int i = MAX_SCREEN_LINES; i != 0; i--) {
                map.attribute("TRTYPD" + i, CotrtlicMap.PROT);
                if (state.rowIsEmpty(i) || ws.protectSelectRows == '1') {
                    map.attribute("TRTSEL" + i, CotrtlicMap.PROT);
                    continue;
                }
                if (ws.selectError[i] == '1') {
                    map.colour("TRTSEL" + i, CotrtlicMap.RED);
                    map.cursor("TRTSEL" + i);
                }
                if (ws.editSelect[i] == 'D' && ws.onlyOneValidAction() && ws.badSelectionAction == LOW) {
                    map.colour("TRTTYP" + i, CotrtlicMap.NEUTRAL);
                    map.colour("TRTYPD" + i, CotrtlicMap.NEUTRAL);
                    map.cursor("TRTSEL" + i);
                }
                if (ws.editSelect[i] == 'U' && ws.onlyOneValidAction() && ws.badSelectionAction == LOW) {
                    map.colour("TRTTYP" + i, CotrtlicMap.NEUTRAL);
                    if (ws.updateStatus == 'Y') {
                        map.cursor("TRTSEL" + i);
                        map.colour("TRTYPD" + i, CotrtlicMap.NEUTRAL);
                    } else {
                        map.cursor("TRTYPD" + i);
                        map.attribute("TRTYPD" + i, CotrtlicMap.UNPROT);
                        if (!ws.rowDescriptionIsValid()) {
                            map.colour("TRTYPD" + i, CotrtlicMap.RED);
                        }
                    }
                }
                map.attribute("TRTSEL" + i, CotrtlicMap.UNPROT);
            }
        }

        /** 2300-SCREEN-ARRAY-INIT: also raises the sticky pending markers (COTRTLIC.cbl:1383-1431). */
        @BusinessRule("BR-COTRTLIC-023")
        @BusinessRule("BR-COTRTLIC-025")
        @BusinessRule("BR-COTRTLIC-027")
        @BusinessRule("BR-COTRTLIC-028")
        @BusinessRule("BR-COTRTLIC-041")
        private void screenArrayInit() {
            for (int i = 1; i <= MAX_SCREEN_LINES; i++) {
                if (state.rowIsEmpty(i)) {
                    continue;
                }
                boolean single = ws.onlyOneValidAction() && ws.badSelectionAction == LOW;
                if (ws.editSelect[i] == 'D' && single) {
                    if (ws.deleteStatus == 'Y') {
                        ws.editSelect[i] = ' ';
                    } else {
                        state.deleteFlag = "Y";
                    }
                }
                map.put("TRTTYP" + i, state.rowCode[i - 1]);
                if (ws.editSelect[i] == 'U' && single) {
                    if (ws.updateStatus == 'Y') {
                        ws.editSelect[i] = ' ';
                    } else {
                        state.updateFlag = "Y";
                    }
                    if (ws.dataChangedFlag == '1') {
                        if (ws.arrayDescriptionFlgs == 'B') {
                            map.put("TRTYPD" + i, LIT_ASTERISK);
                        } else {
                            map.put("TRTYPD" + i, ws.rowDescIn[i]);
                        }
                    } else {
                        map.put("TRTYPD" + i, state.rowDesc[i - 1]);
                    }
                } else {
                    map.put("TRTYPD" + i, state.rowDesc[i - 1]);
                }
                map.put("TRTSEL" + i, String.valueOf(ws.editSelect[i]));
            }
        }

        /** 2400-SETUP-SCREEN-ATTRS: filter echo, protection, colour and cursor (COTRTLIC.cbl:1438-1498). */
        @BusinessRule("BR-COTRTLIC-007")
        @BusinessRule("BR-COTRTLIC-011")
        @BusinessRule("BR-COTRTLIC-033")
        private void setupScreenAttributes() {
            if (!(eibcalenZero
                    || (commarea.pgmContext == CardDemoCommarea.PGM_ENTER && fromProgramIs(LIT_ADMINPGM)))) {
                if (ws.actionsRequested > 0) {
                    map.put("TRTYPE", ws.inTypeCd);
                    map.attribute("TRTYPE", CotrtlicMap.ASKIP);
                    map.colour("TRTYPE", CotrtlicMap.BLUE);
                } else if (ws.editTypeFlag == '1' || ws.editTypeFlag == '0') {
                    map.put("TRTYPE", ws.inTypeCd);
                    map.attribute("TRTYPE", CotrtlicMap.UNPROT);
                } else if (ws.inTypeCd.equals("0 ")) {
                    map.put("TRTYPE", low(2));
                } else {
                    map.put("TRTYPE", low(2));
                    map.attribute("TRTYPE", CotrtlicMap.UNPROT);
                }

                if (ws.actionsRequested > 0) {
                    map.put("TRDESC", ws.inTypeDesc);
                    map.attribute("TRDESC", CotrtlicMap.ASKIP);
                    map.colour("TRDESC", CotrtlicMap.BLUE);
                } else if (ws.editDescFlag == '1' || ws.editDescFlag == '0') {
                    map.put("TRDESC", ws.inTypeDesc);
                    map.attribute("TRDESC", CotrtlicMap.UNPROT);
                } else {
                    map.attribute("TRDESC", CotrtlicMap.UNPROT);
                }
            }

            if (ws.editTypeFlag == '0') {
                map.colour("TRTYPE", CotrtlicMap.RED);
                map.cursor("TRTYPE");
            }
            if (ws.editDescFlag == '0') {
                map.colour("TRDESC", CotrtlicMap.RED);
                map.cursor("TRDESC");
            }
            if (!ws.inputError()) {
                if (!(ws.actionsRequested > 0 && aid != Aid.PF7 && aid != Aid.PF8)) {
                    map.cursor("TRTYPE");
                }
            }
        }

        /** 2500-SETUP-MESSAGE: info/error line choice and centring (COTRTLIC.cbl:1504-1581). */
        @BusinessRule("BR-COTRTLIC-015")
        @BusinessRule("BR-COTRTLIC-016")
        @BusinessRule("BR-COTRTLIC-023")
        @BusinessRule("BR-COTRTLIC-025")
        @BusinessRule("BR-COTRTLIC-028")
        @BusinessRule("BR-COTRTLIC-031")
        @BusinessRule("BR-COTRTLIC-034")
        @BusinessRule("BR-COTRTLIC-035")
        private void setupMessage() {
            boolean nextNotExists = isAllLow(state.nextPageInd);
            boolean filtersUnchanged = ws.typeFilterChanged == LOW && ws.descFilterChanged == LOW;
            boolean oneAction = ws.actionsRequested == 1 && ws.onlyOneValidAction();
            if (ws.deleteStatus == 'Y') {
                ws.infoMsg = x(INFO_DELETE_SUCCESS, 45);
            } else if (ws.updateStatus == 'Y') {
                ws.infoMsg = x(INFO_UPDATE_SUCCESS, 45);
            } else if (ws.editTypeFlag == '0' || ws.editDescFlag == '0') {
                // no info message
            } else if (aid == Aid.ENTER && ws.deletesRequested > 0 && oneAction) {
                if (ws.noInfoMessage() && filtersUnchanged) {
                    ws.infoMsg = x(INFO_DELETE, 45);
                }
            } else if (aid == Aid.ENTER && ws.updatesRequested > 0 && oneAction) {
                if (ws.noInfoMessage() && filtersUnchanged) {
                    ws.infoMsg = x(INFO_UPDATE, 45);
                }
            } else if (aid == Aid.PF7 && state.screenNum == 1) {
                ws.returnMsg = x(MSG_NO_PREVIOUS_PAGES, 75);
            } else if (aid == Aid.PF8 && nextNotExists && state.lastPageDisplayed == 0) {
                ws.returnMsg = x(MSG_NO_MORE_PAGES, 75);
            } else if (aid == Aid.PF8 && nextNotExists) {
                if (ws.noInfoMessage()) {
                    ws.infoMsg = x(INFO_REC_ACTIONS, 45);
                }
                if (state.lastPageDisplayed == 9) {
                    state.lastPageDisplayed = 0;
                }
            } else if (ws.noInfoMessage() || "Y".equals(state.nextPageInd)) {
                ws.infoMsg = x(INFO_REC_ACTIONS, 45);
            } else {
                ws.infoMsg = spaces(45);
            }

            map.put("ERRMSG", ws.returnMsg);

            if (!ws.noInfoMessage() && !ws.returnMsg.equals(x(MSG_NO_RECORDS_FOUND, 75))) {
                map.put("INFOMSG", centre(ws.infoMsg));
                map.colour("INFOMSG", CotrtlicMap.NEUTRAL);
            }
        }
    }

    private static boolean eq(String value, String literal, int width) {
        return x(value == null ? "" : value, width).equals(x(literal, width));
    }
}
