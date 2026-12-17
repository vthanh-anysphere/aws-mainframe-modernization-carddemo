package com.example.modernization.poc.cotrtlic;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import com.example.modernization.facade.CicsContract;
import com.example.modernization.facade.CicsContract.FieldOut;
import com.example.modernization.facade.CicsContract.Request;
import com.example.modernization.facade.CicsContract.Response;
import com.example.modernization.poc.db.Db2SqlCodes;
import com.example.modernization.shared.record.CardDemoCommArea;
import com.example.modernization.shared.record.TransactionTypeRow;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * COTRTLIC (app/app-transaction-type-db2/cbl/COTRTLIC.cbl), transaction CTLI: list, update and
 * delete transaction types, paging 7 rows at a time over Db2 cursors. One {@link #handle} call is
 * one pseudo-conversational task. Each paragraph is a method of {@link Interaction} with the same
 * name in its comment, called in the legacy order; working storage keeps the COBOL widths and
 * LOW-VALUES so the 88-level tests behave as in the legacy program, defects included
 * (migrated/notes/COTRTLIC.md).
 */
@Component
public class CotrtlicProgram implements CicsContract.CicsProgram {
    @BusinessRule("BR-COTRTLIC-039")
    static final String LIT_THISPGM = "COTRTLIC";
    @BusinessRule("BR-COTRTLIC-039")
    static final String LIT_THISTRANID = "CTLI";
    static final String LIT_THISMAPSET = "COTRTLI";
    static final String LIT_THISMAP = "CTRTLIA";
    @BusinessRule("BR-COTRTLIC-039")
    static final String LIT_ADMINPGM = "COADM01C";
    static final String LIT_ADMINTRANID = "CA00";
    @BusinessRule("BR-COTRTLIC-039")
    static final String LIT_ADDTPGM = "COTRTUPC";
    static final String LIT_ADDTTRANID = "CTTU";
    static final char LIT_DELETE_FLAG = 'D';
    static final char LIT_UPDATE_FLAG = 'U';
    @BusinessRule("BR-COTRTLIC-007")
    static final int WS_MAX_SCREEN_LINES = 7;

    /** COTTL01Y. */
    static final String CCDA_TITLE01 = "      AWS Mainframe Modernization       ";
    static final String CCDA_TITLE02 = "              CardDemo                  ";

    static final String INFORM_REC_ACTIONS = "Type U to update, D to delete any record";
    static final String INFORM_DELETE = "Delete HIGHLIGHTED row ? Press F10 to confirm";
    static final String INFORM_UPDATE = "Update HIGHLIGHTED row. Press F10 to save";
    static final String INFORM_DELETE_SUCCESS = "HIGHLIGHTED row deleted.Hit Enter to continue";
    static final String INFORM_UPDATE_SUCCESS = "HIGHLIGHTED row was updated";
    static final String MESG_NO_RECORDS_FOUND = "No records found for this search condition.";
    static final String MESG_NO_MORE_RECORDS = "No more pages for these search conditions";
    static final String MESG_MORE_THAN_1_ACTION = "Please select only 1 action";
    static final String MESG_INVALID_ACTION_CODE = "Action code selected is invalid";
    static final String MESG_NO_CHANGES_DETECTED = "No change detected with respect to database values.";
    static final String MESG_TYPE_FILTER = "TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER";
    static final String MESG_FILTER_NO_RECORDS = "No Records found for these filter conditions";
    static final String MESG_NO_PREVIOUS_PAGES = "No previous pages to display";
    static final String MESG_NO_MORE_PAGES = "No more pages to display";

    /** Db2 SQLCODE for FETCH/CLOSE on a cursor whose OPEN failed. */
    static final int SQLCODE_CURSOR_NOT_OPEN = -501;

    static final char LOW = CotrtlicState.LOW;
    private static final String LIT_ALL_ALPHANUM_FROM =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";

    /** Named fields of map CTRTLIA in BMS order (COTRTLI.bms). */
    static final List<String> MAP_FIELDS;

    static {
        List<String> f = new ArrayList<>(List.of("TRNNAME", "TITLE01", "CURDATE", "PGMNAME", "TITLE02",
                "CURTIME", "PAGENO", "TRTYPE", "TRDESC"));
        for (int i = 1; i <= WS_MAX_SCREEN_LINES; i++) {
            f.add("TRTSEL" + i);
            f.add("TRTTYP" + i);
            f.add("TRTYPD" + i);
        }
        f.add("INFOMSG");
        f.add("ERRMSG");
        MAP_FIELDS = List.copyOf(f);
    }

    private final CotrtlicDao dao;
    private final Clock clock;

    @Autowired
    public CotrtlicProgram(CotrtlicDao dao, ObjectProvider<Clock> clock) {
        this(dao, clock.getIfUnique(Clock::systemDefaultZone));
    }

    public CotrtlicProgram(CotrtlicDao dao, Clock clock) {
        this.dao = dao;
        this.clock = clock;
    }

    @Override
    public String programId() {
        return LIT_THISPGM;
    }

    @Override
    public String transactionId() {
        return LIT_THISTRANID;
    }

    @Override
    public Response handle(Request request) {
        return new Interaction(request).main();
    }

    // ---------------------------------------------------------------- COBOL helpers

    static String low(int n) {
        return String.valueOf(LOW).repeat(n);
    }

    static String spaces(int n) {
        return " ".repeat(n);
    }

    static boolean isLow(String s) {
        return s.chars().allMatch(c -> c == LOW);
    }

    static boolean isSpaces(String s) {
        return s.chars().allMatch(c -> c == ' ');
    }

    /** FUNCTION TRIM: leading and trailing spaces only. */
    static String trim(String s) {
        int b = 0;
        int e = s.length();
        while (b < e && s.charAt(b) == ' ') {
            b++;
        }
        while (e > b && s.charAt(e - 1) == ' ') {
            e--;
        }
        return s.substring(b, e);
    }

    /** FUNCTION UPPER-CASE: a-z only. */
    static String upper(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            b.append(c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
        }
        return b.toString();
    }

    static boolean isNumeric(String s) {
        return s.chars().allMatch(c -> c >= '0' && c <= '9');
    }

    static String pic(String s, int n) {
        return Cobol.pic(s, n);
    }

    /** Symbolic map output field: value (null = LOW-VALUES), attribute and colour constants, length -1. */
    private static final class Out {
        String value;
        String attr;
        String color;
        boolean cursor;
    }

    /** One task: WORKING-STORAGE is fresh for every interaction, as in CICS. */
    private final class Interaction {
        private final Request req;
        private final boolean eibcalenZero;
        private CardDemoCommArea ca;
        private CotrtlicState st;
        /** CCARD-AID after YYYY-STORE-PFKEY: ENTER, CLEAR, PA1, PA2, PFK01..PFK12 or blank. */
        private String ccardAid = "";
        private final Map<String, Out> ctrtliao = new HashMap<>();

        // WS-MISC-STORAGE
        private char inputFlag;
        private char editTypeFlag;
        private char editDescFlag;
        private char typeFilterChanged;
        private char descFilterChanged;
        private char deleteStatus;
        private char updateStatus;
        private char rowSelectionChanged;
        private char badSelectionAction;
        private char arrayDescriptionFlgs;
        private char datachangedFlag;
        private String editVariableName;
        private String editAlphanumOnly;
        private int editAlphanumLength;
        private char editAlphanumOnlyFlags;
        private int recordsCount;
        private final String[] rowTrCodeIn = new String[WS_MAX_SCREEN_LINES];
        private final String[] rowTrDescIn = new String[WS_MAX_SCREEN_LINES];
        private final char[] editSelect = new char[WS_MAX_SCREEN_LINES];
        private final char[] rowTrtselectError = new char[WS_MAX_SCREEN_LINES];
        private int iSelected;
        private int actionsRequested;
        private int deletesRequested;
        private int updatesRequested;
        private int noActionsSelected;
        private int validActionsSelected;
        private char protectSelectRows;
        private String longMsg;
        private String infoMsg;
        private String returnMsg;
        private String stringOut;
        private String startKey;
        private String typeCdFilter;
        private String typeDescFilter;
        private char db2ProcessingFlag;
        private String db2CurrentAction;
        private String inTypeCd;
        private String inTypeDesc;
        private int rowNumber;

        Interaction(Request req) {
            this.req = req;
            this.eibcalenZero = req.firstEntry();
            initializeMiscStorage();
        }

        /** INITIALIZE WS-MISC-STORAGE: VALUE clauses are not reapplied, items become spaces / zero. */
        private void initializeMiscStorage() {
            inputFlag = ' ';
            editTypeFlag = ' ';
            editDescFlag = ' ';
            typeFilterChanged = ' ';
            descFilterChanged = ' ';
            deleteStatus = ' ';
            updateStatus = ' ';
            rowSelectionChanged = ' ';
            badSelectionAction = ' ';
            arrayDescriptionFlgs = ' ';
            datachangedFlag = ' ';
            editVariableName = spaces(25);
            editAlphanumOnly = spaces(256);
            editAlphanumLength = 0;
            editAlphanumOnlyFlags = ' ';
            recordsCount = 0;
            Arrays.fill(rowTrCodeIn, spaces(2));
            Arrays.fill(rowTrDescIn, spaces(50));
            Arrays.fill(editSelect, ' ');
            Arrays.fill(rowTrtselectError, ' ');
            iSelected = 0;
            actionsRequested = 0;
            deletesRequested = 0;
            updatesRequested = 0;
            noActionsSelected = 0;
            validActionsSelected = 0;
            protectSelectRows = ' ';
            longMsg = spaces(800);
            infoMsg = spaces(45);
            returnMsg = spaces(75);
            stringOut = spaces(45);
            startKey = spaces(2);
            typeCdFilter = spaces(2);
            typeDescFilter = spaces(52);
            db2ProcessingFlag = ' ';
            db2CurrentAction = spaces(72);
            inTypeCd = spaces(2);
            inTypeDesc = spaces(50);
            rowNumber = 0;
        }

        private boolean aid(String key) {
            return ccardAid.equals(key);
        }

        private boolean inputError() {
            return inputFlag == '1';
        }

        private boolean inputOk() {
            return inputFlag == '0' || inputFlag == ' ' || inputFlag == LOW;
        }

        private boolean returnMsgOff() {
            return isSpaces(returnMsg);
        }

        private boolean noInfoMessage() {
            return isSpaces(infoMsg) || isLow(infoMsg);
        }

        private boolean onlyOneValidAction() {
            return validActionsSelected == 1;
        }

        private boolean moreThanOneAction() {
            return actionsRequested >= 2 && actionsRequested <= 7;
        }

        private boolean fromThisProgram() {
            return ca.fromProgram().equals(LIT_THISPGM);
        }

        private Out out(String field) {
            return ctrtliao.computeIfAbsent(field, k -> new Out());
        }

        // ------------------------------------------------------------ 0000-MAIN

        @BusinessRule({"BR-COTRTLIC-001", "BR-COTRTLIC-002", "BR-COTRTLIC-003", "BR-COTRTLIC-011",
                "BR-COTRTLIC-023"})
        Response main() {
            returnMsg = spaces(75);
            if (eibcalenZero) {
                st = new CotrtlicState();
                ca = CardDemoCommArea.initial()
                        .withFrom(LIT_THISTRANID, LIT_THISPGM)
                        .withUserType(CardDemoCommArea.USER_TYPE_ADMIN)
                        .withPgmContext(CardDemoCommArea.PGM_ENTER)
                        .withLastMap(LIT_THISMAP, LIT_THISMAPSET);
                st.screenNum = 1;
                st.lastPageDisplayed = 9;
            } else {
                ca = normalize(req.commarea());
                st = CotrtlicState.fromMap(req.programState());
            }

            storePfKey();

            if ((ca.pgmContext() == CardDemoCommArea.PGM_ENTER && !fromThisProgram())
                    || (aid("PFK03") && ca.fromTranId().equals(LIT_ADDTTRANID))) {
                st.initialize();
                ca = ca.withPgmContext(CardDemoCommArea.PGM_ENTER).withLastMap(LIT_THISMAP, ca.lastMapset());
                ccardAid = "ENTER";
                st.screenNum = 1;
                st.lastPageDisplayed = 9;
            }

            if (!eibcalenZero && fromThisProgram()) {
                receiveMap();
            }

            boolean pfkValid = aid("ENTER") || aid("PFK02") || aid("PFK03") || aid("PFK07") || aid("PFK08")
                    || (aid("PFK10") && st.deleteFlag == 'Y')
                    || (aid("PFK10") && st.updateFlag == 'Y');
            if (!pfkValid) {
                ccardAid = "ENTER";
            }

            if (aid("PFK03")) {
                return exitToCaller();
            }
            if (aid("PFK02") && fromThisProgram()) {
                return transferToAdd();
            }

            if (!aid("PFK08")) {
                st.lastPageDisplayed = 9;
            }

            if (aid("PFK10")) {
                if ((st.deleteFlag == 'Y' || st.updateFlag == 'Y')
                        && typeFilterChanged == LOW
                        && descFilterChanged == LOW
                        && rowSelectionChanged == LOW) {
                    // F10 confirmation stands
                } else {
                    ccardAid = "ENTER";
                }
            }

            primingQuery();
            if (db2ProcessingFlag == '1') {
                return sendLongText();
            }

            if (inputError()) {
                return inputErrorRedisplay();
            } else if (aid("PFK07") && st.screenNum == 1) {
                return pageUpOnFirstPage();
            } else if (aid("PFK03")
                    || (ca.pgmContext() == CardDemoCommArea.PGM_REENTER && !fromThisProgram())) {
                return restartFromOtherProgram();
            } else if (aid("PFK08") && st.nextPageInd == 'Y') {
                return pageDown();
            } else if (aid("PFK07") && st.screenNum != 1) {
                return pageUp();
            } else if (aid("ENTER") && deletesRequested > 0 && fromThisProgram()) {
                return deleteOrUpdateRequested();
            } else if (aid("PFK10") && deletesRequested > 0 && fromThisProgram()) {
                return confirmDelete();
            } else if (aid("ENTER") && updatesRequested > 0 && fromThisProgram()) {
                return deleteOrUpdateRequested();
            } else if (aid("PFK10") && updatesRequested > 0 && fromThisProgram()) {
                confirmUpdate();
            } else {
                startKey = st.firstTrCode;
                readForward();
                sendMap();
                return commonReturn();
            }
            return commonReturn();
        }

        /** EVALUATE WHEN INPUT-ERROR: redisplay, re-reading only when both filters are usable. */
        @BusinessRule("BR-COTRTLIC-013")
        private Response inputErrorRedisplay() {
            startKey = st.firstTrCode;
            if (editTypeFlag != '0' && editDescFlag != '0') {
                readForward();
            }
            sendMap();
            return commonReturn();
        }

        @BusinessRule("BR-COTRTLIC-017")
        private Response pageUpOnFirstPage() {
            startKey = st.firstTrCode;
            readForward();
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK03 (unreachable) / WHEN CDEMO-PGM-REENTER AND from another program. */
        @BusinessRule("BR-COTRTLIC-002")
        private Response restartFromOtherProgram() {
            ca = CardDemoCommArea.initial();
            st.initialize();
            initializeMiscStorage();
            ca = ca.withFrom(LIT_THISTRANID, LIT_THISPGM)
                    .withLastMap(LIT_THISMAP, LIT_THISMAPSET)
                    .withUserType(CardDemoCommArea.USER_TYPE_ADMIN)
                    .withPgmContext(CardDemoCommArea.PGM_ENTER);
            st.screenNum = 1;
            st.lastPageDisplayed = 9;
            startKey = st.firstTrCode;
            readForward();
            sendMap();
            return commonReturn();
        }

        @BusinessRule({"BR-COTRTLIC-014", "BR-COTRTLIC-018"})
        private Response pageDown() {
            startKey = st.lastTrCode;
            st.screenNum = (st.screenNum + 1) % 10;
            readForward();
            Arrays.fill(editSelect, ' ');
            sendMap();
            return commonReturn();
        }

        @BusinessRule({"BR-COTRTLIC-016", "BR-COTRTLIC-018"})
        private Response pageUp() {
            startKey = st.firstTrCode;
            st.screenNum = Math.abs(st.screenNum - 1) % 10;
            readBackwards();
            Arrays.fill(editSelect, ' ');
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-ENTER AND WS-DELETES-REQUESTED > 0 / WS-UPDATES-REQUESTED > 0. */
        @BusinessRule({"BR-COTRTLIC-024", "BR-COTRTLIC-027"})
        private Response deleteOrUpdateRequested() {
            startKey = st.firstTrCode;
            if (editTypeFlag != '0' && editDescFlag != '0') {
                readForward();
            }
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK10 AND WS-DELETES-REQUESTED > 0: the page is not re-read. */
        @BusinessRule("BR-COTRTLIC-025")
        private Response confirmDelete() {
            deleteRecord();
            deleteStatus = st.deleteFlag == LOW ? 'Y' : LOW;
            sendMap();
            if (deleteStatus == 'Y') {
                ca = CardDemoCommArea.initial();
                st.initialize();
                initializeMiscStorage();
                ca = ca.withPgmContext(CardDemoCommArea.PGM_ENTER);
                st.screenNum = 1;
                st.lastPageDisplayed = 9;
            }
            return commonReturn();
        }

        @BusinessRule("BR-COTRTLIC-030")
        private void confirmUpdate() {
            updateRecord();
            if (st.updateFlag == LOW) {
                updateStatus = 'Y';
            }
            startKey = st.firstTrCode;
            readForward();
            sendMap();
        }

        /** COMMON-RETURN: EXEC CICS RETURN TRANSID(CTLI) COMMAREA(WS-COMMAREA). */
        @BusinessRule("BR-COTRTLIC-038")
        private Response commonReturn() {
            ca = ca.withFrom(LIT_THISTRANID, LIT_THISPGM).withLastMap(LIT_THISMAP, LIT_THISMAPSET);
            CicsContract.Builder b = Response.builder()
                    .ending(CicsContract.Ending.RETURN_TRANSID)
                    .nextTransactionId(LIT_THISTRANID)
                    .map(LIT_THISMAPSET, LIT_THISMAP)
                    .commarea(ca)
                    .programState(st.toMap());
            for (String name : MAP_FIELDS) {
                b.field(name, fieldOut(name));
            }
            return b.build();
        }

        /** PF3 block of 0000-MAIN: SYNCPOINT then XCTL to the caller or the Admin menu. */
        @BusinessRule("BR-COTRTLIC-004")
        private Response exitToCaller() {
            String fromTran = ca.fromTranId();
            String toTran = isLow(fromTran) || isSpaces(fromTran) || fromTran.equals(LIT_THISTRANID)
                    ? LIT_ADMINTRANID : fromTran;
            String fromPgm = ca.fromProgram();
            String toPgm = isLow(fromPgm) || isSpaces(fromPgm) || fromPgm.equals(LIT_THISPGM)
                    ? LIT_ADMINPGM : fromPgm;
            ca = ca.withTo(toTran, toPgm)
                    .withFrom(LIT_THISTRANID, LIT_THISPGM)
                    .withUserType(CardDemoCommArea.USER_TYPE_ADMIN)
                    .withPgmContext(CardDemoCommArea.PGM_ENTER)
                    .withLastMap(LIT_THISMAP, LIT_THISMAPSET);
            return Response.builder().xctl(toPgm.trim()).commarea(ca).programState(Map.of()).build();
        }

        /** PF2 block of 0000-MAIN: XCTL to COTRTUPC. */
        @BusinessRule("BR-COTRTLIC-005")
        private Response transferToAdd() {
            ca = ca.withFrom(LIT_THISTRANID, LIT_THISPGM)
                    .withUserType(CardDemoCommArea.USER_TYPE_USER)
                    .withPgmContext(CardDemoCommArea.PGM_ENTER)
                    .withLastMap(LIT_THISMAP, LIT_THISMAPSET)
                    .withTo(ca.toTranId(), LIT_ADDTPGM);
            return Response.builder().xctl(LIT_ADDTPGM).commarea(ca).programState(Map.of()).build();
        }

        /** SEND-LONG-TEXT: SEND TEXT FROM(WS-LONG-MSG) then RETURN without TRANSID. */
        @BusinessRule("BR-COTRTLIC-006")
        private Response sendLongText() {
            return Response.builder().ending(CicsContract.Ending.END).text(longMsg).programState(Map.of()).build();
        }

        /** YYYY-STORE-PFKEY (CSSTRPFY): PF13-PF24 fold onto PF1-PF12; PA3 is not mapped. */
        @BusinessRule("BR-COTRTLIC-003")
        private void storePfKey() {
            String a = req.aid() == null ? "" : req.aid().trim().toUpperCase();
            switch (a) {
                case "ENTER", "CLEAR", "PA1", "PA2" -> ccardAid = a;
                default -> {
                    if (a.matches("PF([1-9]|1[0-9]|2[0-4])")) {
                        int n = Integer.parseInt(a.substring(2));
                        ccardAid = String.format("PFK%02d", n > 12 ? n - 12 : n);
                    }
                }
            }
        }

        // ------------------------------------------------------------ 1000-RECEIVE-MAP

        private void receiveMap() {
            receiveScreen();
            editInputs();
        }

        /** Received field as BMS fills TRxxxxI: not sent or empty = LOW-VALUES, else space padded. */
        private String received(String field, int length) {
            String v = req.field(field);
            return v == null || v.isEmpty() ? low(length) : pic(v, length);
        }

        /** 1100-RECEIVE-SCREEN. */
        @BusinessRule("BR-COTRTLIC-028")
        private void receiveScreen() {
            inTypeCd = received("TRTYPE", 2);
            inTypeDesc = received("TRDESC", 50);
            for (int i = 1; i <= WS_MAX_SCREEN_LINES; i++) {
                editSelect[i - 1] = received("TRTSEL" + i, 1).charAt(0);
                rowTrCodeIn[i - 1] = received("TRTTYP" + i, 2);
                rowTrDescIn[i - 1] = low(50);
                String d = received("TRTYPD" + i, 50);
                if (!d.equals(pic("*", 50)) && !isSpaces(d)) {
                    rowTrDescIn[i - 1] = pic(trim(d), 50);
                }
            }
        }

        /** 1200-EDIT-INPUTS: rows first, then description, then type code, then cross edits. */
        @BusinessRule("BR-COTRTLIC-034")
        private void editInputs() {
            inputFlag = '0';
            protectSelectRows = '0';
            editArray();
            editDesc();
            editTypeCd();
            crossEdits();
        }

        /**
         * 1210-EDIT-ARRAY. The filter-changed flags tested first are still at their INITIALIZE
         * value here (1220/1230 run later), so row selections are never discarded.
         */
        @BusinessRule({"BR-COTRTLIC-011", "BR-COTRTLIC-020", "BR-COTRTLIC-021", "BR-COTRTLIC-023"})
        private void editArray() {
            actionsRequested = 0;
            noActionsSelected = 0;
            deletesRequested = 0;
            updatesRequested = 0;
            validActionsSelected = 0;

            if (typeFilterChanged == 'Y' || descFilterChanged == 'Y') {
                Arrays.fill(editSelect, ' ');
                return;
            }
            for (char c : editSelect) {
                if (c == ' ' || c == LOW) {
                    noActionsSelected++;
                } else if (c == LIT_DELETE_FLAG) {
                    deletesRequested++;
                } else if (c == LIT_UPDATE_FLAG) {
                    updatesRequested++;
                }
            }
            actionsRequested = WS_MAX_SCREEN_LINES - noActionsSelected;
            validActionsSelected = deletesRequested + updatesRequested;

            iSelected = 0;
            badSelectionAction = LOW;
            for (int i = WS_MAX_SCREEN_LINES; i != 0; i--) {
                char c = editSelect[i - 1];
                if (c == 'D' || c == 'U') {
                    iSelected = i;
                    if (moreThanOneAction()) {
                        rowTrtselectError[i - 1] = '1';
                        badSelectionAction = 'Y';
                    }
                    if (c == 'U') {
                        editArrayDesc(i);
                    }
                } else if (c == ' ' || c == LOW) {
                    // SELECT-BLANK
                } else {
                    inputFlag = '1';
                    rowTrtselectError[i - 1] = '1';
                    badSelectionAction = 'Y';
                    returnMsg = pic(MESG_INVALID_ACTION_CODE, 75);
                }
            }

            if (iSelected == st.rowSelected) {
                rowSelectionChanged = LOW;
            } else {
                rowSelectionChanged = 'Y';
                st.rowSelected = iSelected;
            }

            if (moreThanOneAction()) {
                inputFlag = '1';
                returnMsg = pic(MESG_MORE_THAN_1_ACTION, 75);
            }
        }

        /** 1211-EDIT-ARRAY-DESC. */
        @BusinessRule({"BR-COTRTLIC-028", "BR-COTRTLIC-029"})
        private void editArrayDesc(int i) {
            datachangedFlag = '0';
            String in = trim(rowTrDescIn[i - 1]);
            String db = trim(st.rowDesc[i - 1]);
            if (upper(in).equals(upper(db)) && in.length() == db.length()) {
                returnMsg = pic(MESG_NO_CHANGES_DETECTED, 75);
                return;
            }
            datachangedFlag = '1';
            arrayDescriptionFlgs = '0';
            editVariableName = pic("Transaction Desc", 25);
            editAlphanumOnly = pic(rowTrDescIn[i - 1], 256);
            editAlphanumLength = 50;
            editAlphanumReqd();
            arrayDescriptionFlgs = editAlphanumOnlyFlags;
        }

        /** 1220-EDIT-TYPECD and its EXIT paragraph (which also runs after GO TO). */
        @BusinessRule({"BR-COTRTLIC-009", "BR-COTRTLIC-011"})
        private void editTypeCd() {
            editTypeFlag = ' ';
            if (isLow(inTypeCd) || isSpaces(inTypeCd) || inTypeCd.equals("00")) {
                editTypeFlag = ' ';
                typeCdFilter = "00";
            } else if (!isNumeric(inTypeCd)) {
                inputFlag = '1';
                editTypeFlag = '0';
                protectSelectRows = '1';
                returnMsg = pic(MESG_TYPE_FILTER, 75);
            } else {
                typeCdFilter = inTypeCd;
                editTypeFlag = '1';
            }

            if (inTypeCd.equals(st.typeCd)
                    || (editTypeFlag == ' '
                        && (st.typeCd.equals("00") || isLow(st.typeCd) || isSpaces(st.typeCd)))) {
                typeFilterChanged = LOW;
            } else {
                st.initializePaging();
                st.typeCd = inTypeCd;
                typeFilterChanged = 'Y';
            }
        }

        /** 1230-EDIT-DESC and its EXIT paragraph. */
        @BusinessRule({"BR-COTRTLIC-010", "BR-COTRTLIC-011"})
        private void editDesc() {
            editDescFlag = ' ';
            if (isLow(inTypeDesc) || isSpaces(inTypeDesc)) {
                editDescFlag = ' ';
            } else {
                editDescFlag = '1';
                typeDescFilter = Cobol.stringInto(typeDescFilter, "%" + trim(inTypeDesc) + "%");
            }

            if (inTypeDesc.equals(st.typeDesc)
                    || (editDescFlag == ' ' && (isLow(st.typeDesc) || isSpaces(st.typeDesc)))) {
                descFilterChanged = LOW;
            } else {
                st.initializePaging();
                st.typeDesc = inTypeDesc;
                descFilterChanged = 'Y';
            }
        }

        /** 1240-EDIT-ALPHANUM-REQD. */
        @BusinessRule({"BR-COTRTLIC-028", "BR-COTRTLIC-034"})
        private void editAlphanumReqd() {
            editAlphanumOnlyFlags = '0';
            String field = editAlphanumOnly.substring(0, editAlphanumLength);
            if (isLow(field) || isSpaces(field) || trim(field).isEmpty()) {
                inputFlag = '1';
                editAlphanumOnlyFlags = 'B';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " must be supplied.");
                }
                return;
            }
            StringBuilder converted = new StringBuilder(field.length());
            for (char c : field.toCharArray()) {
                converted.append(LIT_ALL_ALPHANUM_FROM.indexOf(c) >= 0 ? ' ' : c);
            }
            if (!trim(converted.toString()).isEmpty()) {
                inputFlag = '1';
                editAlphanumOnlyFlags = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg,
                            trim(editVariableName) + " can have numbers or alphabets only.");
                }
                return;
            }
            editAlphanumOnlyFlags = LOW;
        }

        /** 1290-CROSS-EDITS. */
        @BusinessRule({"BR-COTRTLIC-012", "BR-COTRTLIC-034"})
        private void crossEdits() {
            if (!(editTypeFlag == '1' || editDescFlag == '1')) {
                return;
            }
            checkFilters();
            if (recordsCount == 0) {
                inputFlag = '1';
                if (editTypeFlag == '1') {
                    editTypeFlag = '0';
                }
                if (editDescFlag == '1') {
                    editDescFlag = '0';
                }
                protectSelectRows = '1';
                returnMsg = pic(MESG_FILTER_NO_RECORDS, 75);
            }
        }

        // ------------------------------------------------------------ 2000-SEND-MAP

        private void sendMap() {
            screenInit();
            setupArrayAttribs();
            screenArrayInit();
            setupScreenAttrs();
            setupMessage();
        }

        /** 2100-SCREEN-INIT: MOVE LOW-VALUES TO CTRTLIAO, header fields, page number. */
        @BusinessRule({"BR-COTRTLIC-036", "BR-COTRTLIC-018"})
        private void screenInit() {
            ctrtliao.clear();
            LocalDateTime now = LocalDateTime.now(clock);
            out("TITLE01").value = CCDA_TITLE01;
            out("TITLE02").value = CCDA_TITLE02;
            out("TRNNAME").value = LIT_THISTRANID;
            out("PGMNAME").value = LIT_THISPGM;
            out("CURDATE").value = String.format("%02d/%02d/%02d",
                    now.getMonthValue(), now.getDayOfMonth(), now.getYear() % 100);
            out("CURTIME").value = String.format("%02d:%02d:%02d",
                    now.getHour(), now.getMinute(), now.getSecond());
            out("PAGENO").value = pic(String.valueOf(st.screenNum), 3);
            infoMsg = spaces(45);
            out("INFOMSG").value = infoMsg;
            out("INFOMSG").color = "DFHBMDAR";
        }

        /** 2200-SETUP-ARRAY-ATTRIBS. */
        @BusinessRule({"BR-COTRTLIC-022", "BR-COTRTLIC-020", "BR-COTRTLIC-021", "BR-COTRTLIC-024",
                "BR-COTRTLIC-027"})
        private void setupArrayAttribs() {
            for (int i = WS_MAX_SCREEN_LINES; i != 0; i--) {
                Out sel = out("TRTSEL" + i);
                Out typ = out("TRTTYP" + i);
                Out desc = out("TRTYPD" + i);
                desc.attr = "DFHBMPRF";
                char c = editSelect[i - 1];
                if (st.rowIsLowValues(i) || protectSelectRows == '1') {
                    sel.attr = "DFHBMPRO";
                } else {
                    if (rowTrtselectError[i - 1] == '1') {
                        sel.color = "DFHRED";
                        sel.cursor = true;
                    }
                    if (c == 'D' && onlyOneValidAction() && badSelectionAction == LOW) {
                        typ.color = "DFHNEUTR";
                        desc.color = "DFHNEUTR";
                        sel.cursor = true;
                    }
                    if (c == 'U' && onlyOneValidAction() && badSelectionAction == LOW) {
                        typ.color = "DFHNEUTR";
                        if (updateStatus == 'Y') {
                            sel.cursor = true;
                            desc.color = "DFHNEUTR";
                        } else {
                            desc.cursor = true;
                            desc.attr = "DFHBMFSE";
                            if (!(arrayDescriptionFlgs == LOW || arrayDescriptionFlgs == ' ')) {
                                desc.color = "DFHRED";
                            }
                        }
                    }
                    sel.attr = "DFHBMFSE";
                }
            }
        }

        /** 2300-SCREEN-ARRAY-INIT: also where a delete / update confirmation becomes pending. */
        @BusinessRule({"BR-COTRTLIC-024", "BR-COTRTLIC-025", "BR-COTRTLIC-027"})
        private void screenArrayInit() {
            for (int i = 1; i <= WS_MAX_SCREEN_LINES; i++) {
                if (st.rowIsLowValues(i)) {
                    continue;
                }
                if (editSelect[i - 1] == 'D' && onlyOneValidAction() && badSelectionAction == LOW) {
                    if (deleteStatus == 'Y') {
                        editSelect[i - 1] = ' ';
                    } else {
                        st.deleteFlag = 'Y';
                    }
                }
                out("TRTTYP" + i).value = st.rowCode[i - 1];
                if (editSelect[i - 1] == 'U' && onlyOneValidAction() && badSelectionAction == LOW) {
                    if (updateStatus == 'Y') {
                        editSelect[i - 1] = ' ';
                    } else {
                        st.updateFlag = 'Y';
                    }
                    if (datachangedFlag == '1') {
                        out("TRTYPD" + i).value = arrayDescriptionFlgs == 'B'
                                ? pic("*", 50) : rowTrDescIn[i - 1];
                    } else {
                        out("TRTYPD" + i).value = st.rowDesc[i - 1];
                    }
                } else {
                    out("TRTYPD" + i).value = st.rowDesc[i - 1];
                }
                out("TRTSEL" + i).value = String.valueOf(editSelect[i - 1]);
            }
        }

        /** 2400-SETUP-SCREEN-ATTRS. */
        @BusinessRule({"BR-COTRTLIC-037", "BR-COTRTLIC-009", "BR-COTRTLIC-012"})
        private void setupScreenAttrs() {
            Out type = out("TRTYPE");
            Out desc = out("TRDESC");
            if (eibcalenZero
                    || (ca.pgmContext() == CardDemoCommArea.PGM_ENTER && ca.fromProgram().equals(LIT_ADMINPGM))) {
                // filters stay empty
            } else {
                if (actionsRequested > 0) {
                    type.value = inTypeCd;
                    type.attr = "DFHBMASF";
                    type.color = "DFHBLUE";
                } else if (editTypeFlag == '1' || editTypeFlag == '0') {
                    type.value = inTypeCd;
                    type.attr = "DFHBMFSE";
                } else if (inTypeCd.equals("0 ")) {
                    type.value = null;
                } else {
                    type.value = null;
                    type.attr = "DFHBMFSE";
                }

                if (actionsRequested > 0) {
                    desc.value = inTypeDesc;
                    desc.attr = "DFHBMASF";
                    desc.color = "DFHBLUE";
                } else if (editDescFlag == '1' || editDescFlag == '0') {
                    desc.value = inTypeDesc;
                    desc.attr = "DFHBMFSE";
                } else {
                    desc.attr = "DFHBMFSE";
                }
            }

            if (editTypeFlag == '0') {
                type.color = "DFHRED";
                type.cursor = true;
            }
            if (editDescFlag == '0') {
                desc.color = "DFHRED";
                desc.cursor = true;
            }
            if (inputOk()) {
                if (actionsRequested > 0 && !aid("PFK07") && !aid("PFK08")) {
                    // cursor stays on the row
                } else {
                    type.cursor = true;
                }
            }
        }

        /** 2500-SETUP-MESSAGE: info line choice, error line, centring. */
        @BusinessRule({"BR-COTRTLIC-035", "BR-COTRTLIC-015", "BR-COTRTLIC-017", "BR-COTRTLIC-019",
                "BR-COTRTLIC-024", "BR-COTRTLIC-027"})
        private void setupMessage() {
            boolean onlyOneAction = actionsRequested == 1;
            if (deleteStatus == 'Y') {
                infoMsg = pic(INFORM_DELETE_SUCCESS, 45);
            } else if (updateStatus == 'Y') {
                infoMsg = pic(INFORM_UPDATE_SUCCESS, 45);
            } else if (editTypeFlag == '0' || editDescFlag == '0') {
                // no info line while a filter is in error
            } else if (aid("ENTER") && deletesRequested > 0 && onlyOneAction && onlyOneValidAction()) {
                if (noInfoMessage() && typeFilterChanged == LOW && descFilterChanged == LOW) {
                    infoMsg = pic(INFORM_DELETE, 45);
                }
            } else if (aid("ENTER") && updatesRequested > 0 && onlyOneAction && onlyOneValidAction()) {
                if (noInfoMessage() && typeFilterChanged == LOW && descFilterChanged == LOW) {
                    infoMsg = pic(INFORM_UPDATE, 45);
                }
            } else if (aid("PFK07") && st.screenNum == 1) {
                returnMsg = pic(MESG_NO_PREVIOUS_PAGES, 75);
            } else if (aid("PFK08") && st.nextPageInd == LOW && st.lastPageDisplayed == 0) {
                returnMsg = pic(MESG_NO_MORE_PAGES, 75);
            } else if (aid("PFK08") && st.nextPageInd == LOW) {
                if (noInfoMessage()) {
                    infoMsg = pic(INFORM_REC_ACTIONS, 45);
                }
                if (st.lastPageDisplayed == 9 && st.nextPageInd == LOW) {
                    st.lastPageDisplayed = 0;
                }
            } else if (noInfoMessage() || st.nextPageInd == 'Y') {
                infoMsg = pic(INFORM_REC_ACTIONS, 45);
            } else {
                infoMsg = spaces(45);
            }

            out("ERRMSG").value = pic(returnMsg, 78);

            int len = trim(infoMsg).length();
            int mid = (45 - len) / 2 + 1;
            if (len > 0) {
                stringOut = stringOut.substring(0, mid - 1) + infoMsg.substring(0, len)
                        + stringOut.substring(mid - 1 + len);
            }
            if (!noInfoMessage() && !returnMsg.equals(pic(MESG_NO_RECORDS_FOUND, 75))) {
                out("INFOMSG").value = stringOut;
                out("INFOMSG").color = "DFHNEUTR";
            }
        }

        // ------------------------------------------------------------ 8000 / 8100 reads

        /**
         * 8000-READ-FORWARD. OPEN returns every row the loop can FETCH (7 plus one look-ahead),
         * so FETCH and CLOSE cannot fail separately; their error branches have no Java trigger.
         */
        @BusinessRule({"BR-COTRTLIC-007", "BR-COTRTLIC-008", "BR-COTRTLIC-014", "BR-COTRTLIC-015",
                "BR-COTRTLIC-018", "BR-COTRTLIC-019", "BR-COTRTLIC-033"})
        private void readForward() {
            st.rowsLowValues();
            CotrtlicDao.CursorRows cursor = dao.openForward(startKey, editTypeFlag, typeCdFilter,
                    editDescFlag, typeDescFilter);
            if (cursor.openSqlcode() != Db2SqlCodes.OK) {
                db2ProcessingFlag = '1';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("C-TR-TYPE-FORWARD Open", 72);
                    formatDb2Message(cursor.openSqlcode(), cursor.dbText());
                }
                return;
            }
            List<TransactionTypeRow> rows = cursor.rows();
            int next = 0;
            rowNumber = 0;
            st.nextPageInd = 'Y';
            boolean readLoopExit = false;
            while (!readLoopExit) {
                String dclTrType = spaces(2);
                String dclTrDesc = spaces(50);
                if (next < rows.size()) {
                    TransactionTypeRow r = rows.get(next++);
                    dclTrType = pic(r.trType(), 2);
                    dclTrDesc = pic(r.description(), 50);
                    rowNumber++;
                    st.rowCode[rowNumber - 1] = dclTrType;
                    st.rowDesc[rowNumber - 1] = dclTrDesc;
                    if (rowNumber == 1) {
                        st.firstTrCode = dclTrType;
                        if (st.screenNum == 0) {
                            st.screenNum = (st.screenNum + 1) % 10;
                        }
                    }
                    if (rowNumber == WS_MAX_SCREEN_LINES) {
                        readLoopExit = true;
                        st.lastTrCode = dclTrType;
                        if (next < rows.size()) {
                            TransactionTypeRow lookAhead = rows.get(next++);
                            st.nextPageInd = 'Y';
                            st.lastTrCode = pic(lookAhead.trType(), 2);
                        } else {
                            st.nextPageInd = LOW;
                            if (returnMsgOff() && aid("PFK08")) {
                                returnMsg = pic(MESG_NO_MORE_RECORDS, 75);
                            }
                        }
                    }
                } else {
                    readLoopExit = true;
                    st.nextPageInd = LOW;
                    st.lastTrCode = dclTrType;
                    if (returnMsgOff() && aid("PFK08")) {
                        returnMsg = pic(MESG_NO_MORE_RECORDS, 75);
                    }
                    if (st.screenNum == 1 && rowNumber == 0) {
                        returnMsg = pic(MESG_NO_RECORDS_FOUND, 75);
                    }
                }
            }
        }

        /**
         * 8100-READ-BACKWARDS. Fewer than 7 earlier rows end in SQLCODE +100, which this paragraph
         * treats as a fetch error; the cursor is closed even when OPEN failed.
         */
        @BusinessRule({"BR-COTRTLIC-016", "BR-COTRTLIC-033"})
        private void readBackwards() {
            st.rowsLowValues();
            st.lastTrCode = st.firstTrCode;
            rowNumber = WS_MAX_SCREEN_LINES;
            st.nextPageInd = 'Y';
            CotrtlicDao.CursorRows cursor = dao.openBackward(startKey, editTypeFlag, typeCdFilter,
                    editDescFlag, typeDescFilter);
            boolean open = cursor.openSqlcode() == Db2SqlCodes.OK;
            if (!open) {
                db2ProcessingFlag = '1';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("C-TR-TYPE-BACKWARD Open", 72);
                    formatDb2Message(cursor.openSqlcode(), cursor.dbText());
                }
            }
            List<TransactionTypeRow> rows = cursor.rows();
            int next = 0;
            boolean readLoopExit = false;
            while (!readLoopExit) {
                int sqlcode;
                String dclTrType = spaces(2);
                String dclTrDesc = spaces(50);
                if (!open) {
                    sqlcode = SQLCODE_CURSOR_NOT_OPEN;
                } else if (next < rows.size()) {
                    TransactionTypeRow r = rows.get(next++);
                    dclTrType = pic(r.trType(), 2);
                    dclTrDesc = pic(r.description(), 50);
                    sqlcode = Db2SqlCodes.OK;
                } else {
                    sqlcode = Db2SqlCodes.NOT_FOUND;
                }
                if (sqlcode == Db2SqlCodes.OK) {
                    st.rowCode[rowNumber - 1] = dclTrType;
                    st.rowDesc[rowNumber - 1] = dclTrDesc;
                    rowNumber--;
                    if (rowNumber == 0) {
                        readLoopExit = true;
                        st.firstTrCode = dclTrType;
                    }
                } else {
                    readLoopExit = true;
                    db2ProcessingFlag = '1';
                    if (returnMsgOff()) {
                        db2CurrentAction = pic("Error on fetch Cursor C-TR-TYPE-BACKWARD", 72);
                        formatDb2Message(sqlcode, "");
                    }
                }
            }
            // 9550-CLOSE-BACK-CURSOR
            if (!open) {
                db2ProcessingFlag = '1';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("C-TR-TYPE-BACKWARD close", 72);
                    formatDb2Message(SQLCODE_CURSOR_NOT_OPEN, "");
                }
            }
        }

        // ------------------------------------------------------------ 9xxx Db2 paragraphs

        /** 9100-CHECK-FILTERS: on failure the count stays 0, so 1290 overwrites the message. */
        @BusinessRule("BR-COTRTLIC-012")
        private void checkFilters() {
            CotrtlicDao.Count c = dao.countMatching(editTypeFlag, typeCdFilter, editDescFlag, typeDescFilter);
            if (c.sqlcode() == Db2SqlCodes.OK) {
                recordsCount = c.count();
            } else {
                inputFlag = '1';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Error reading TRANSACTION_TYPE table ", 72);
                    formatDb2Message(c.sqlcode(), c.dbText());
                }
            }
        }

        /** 9200-UPDATE-RECORD: DCL-TR-DESCRIPTION-LEN = LENGTH OF the 50-byte input row, always 50. */
        @BusinessRule({"BR-COTRTLIC-030", "BR-COTRTLIC-031"})
        private void updateRecord() {
            String dclTrType = rowTrCodeIn[iSelected - 1];
            String dclTrDescription = pic(trim(rowTrDescIn[iSelected - 1]), 50);
            CotrtlicDao.Outcome o = dao.updateDescription(dclTrType, dclTrDescription);
            int sqlcode = o.sqlcode();
            if (sqlcode == Db2SqlCodes.OK) {
                st.updateFlag = LOW;
                if (noInfoMessage()) {
                    infoMsg = pic(INFORM_UPDATE_SUCCESS, 45);
                }
            } else if (sqlcode == Db2SqlCodes.NOT_FOUND) {
                st.updateFlag = 'Y';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Record not found. Deleted by others ? ", 72);
                    formatDb2Message(sqlcode, o.dbText());
                }
            } else if (sqlcode == Db2SqlCodes.DEADLOCK_OR_TIMEOUT) {
                st.updateFlag = 'Y';
                inputFlag = '1';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Deadlock. Someone else updating ?", 72);
                    formatDb2Message(sqlcode, o.dbText());
                }
            } else if (sqlcode < 0) {
                st.updateFlag = 'Y';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Update failed with", 72);
                    formatDb2Message(sqlcode, o.dbText());
                }
            }
        }

        /** 9300-DELETE-RECORD: the code comes from the screen row, not from the saved page. */
        @BusinessRule({"BR-COTRTLIC-025", "BR-COTRTLIC-026"})
        private void deleteRecord() {
            String dclTrType = rowTrCodeIn[iSelected - 1];
            CotrtlicDao.Outcome o = dao.delete(dclTrType);
            int sqlcode = o.sqlcode();
            if (sqlcode == Db2SqlCodes.OK) {
                st.deleteFlag = LOW;
                if (noInfoMessage()) {
                    infoMsg = pic(INFORM_DELETE_SUCCESS, 45);
                }
            } else if (sqlcode == Db2SqlCodes.PARENT_KEY_DELETE) {
                st.deleteFlag = 'Y';
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Please delete associated child records first:", 72);
                    formatDb2Message(sqlcode, o.dbText());
                }
            } else {
                if (returnMsgOff()) {
                    db2CurrentAction = pic("Delete failed with message:", 72);
                    formatDb2Message(sqlcode, o.dbText());
                }
            }
        }

        /** 9998-PRIMING-QUERY (CSDB2RPY). */
        @BusinessRule("BR-COTRTLIC-006")
        private void primingQuery() {
            CotrtlicDao.Outcome o = dao.primingQuery();
            if (o.sqlcode() != Db2SqlCodes.OK) {
                db2ProcessingFlag = '1';
                db2CurrentAction = pic("Db2 access failure. ", 72);
                formatDb2Message(o.sqlcode(), o.dbText());
            }
        }

        /**
         * 9999-FORMAT-DB2-MESSAGE (CSDB2RPY). The DSNTIAC text (10 lines of 72) is replaced by the
         * PostgreSQL message; WS-LONG-MSG is then cut to the 75 bytes of WS-RETURN-MSG.
         */
        @BusinessRule("BR-COTRTLIC-032")
        private void formatDb2Message(int sqlcode, String dbText) {
            String dispSqlcode = Cobol.floatingMinus(sqlcode, 5);
            String dsntiacFmtdText = pic(dbText == null ? "" : dbText.replace('\n', ' '), 720);
            longMsg = Cobol.stringInto(longMsg,
                    trim(db2CurrentAction) + " SQLCODE:" + dispSqlcode + " " + dsntiacFmtdText);
            returnMsg = longMsg.substring(0, 75);
        }

        // ------------------------------------------------------------ response

        private FieldOut fieldOut(String name) {
            Out o = ctrtliao.get(name);
            String value = o == null || o.value == null ? "" : o.value.replace(String.valueOf(LOW), "");
            Set<String> attrs = o == null || o.attr == null ? defaultAttributes(name) : attributeWords(o.attr);
            String color = o == null || o.color == null ? defaultColor(name) : colorName(o.color, name);
            return new FieldOut(value, attrs, color, o != null && o.cursor);
        }
    }

    // ---------------------------------------------------------------- BMS mapping

    private static CardDemoCommArea normalize(CardDemoCommArea c) {
        if (c == null) {
            return CardDemoCommArea.initial();
        }
        return new CardDemoCommArea(pic(c.fromTranId(), 4), pic(c.fromProgram(), 8), pic(c.toTranId(), 4),
                pic(c.toProgram(), 8), pic(c.userId(), 8), pic(c.userType(), 1), c.pgmContext(), c.custId(),
                pic(c.custFname(), 25), pic(c.custMname(), 25), pic(c.custLname(), 25), c.acctId(),
                pic(c.acctStatus(), 1), c.cardNum(), pic(c.lastMap(), 7), pic(c.lastMapset(), 7));
    }

    /** DFHBMSCA attribute constants used by the program, as BMS words. */
    static Set<String> attributeWords(String constant) {
        return switch (constant) {
            case "DFHBMPRO" -> Set.of("PROT", "NORM");
            case "DFHBMPRF" -> Set.of("PROT", "NORM", "FSET");
            case "DFHBMFSE" -> Set.of("UNPROT", "NORM", "FSET");
            case "DFHBMASF" -> Set.of("ASKIP", "NORM", "FSET");
            default -> throw new IllegalArgumentException(constant);
        };
    }

    /** ATTRB of each named field in COTRTLI.bms (IC omitted: SEND MAP CURSOR positions the cursor). */
    static Set<String> defaultAttributes(String field) {
        if (field.startsWith("TRTSEL") || field.startsWith("TRTTYP")) {
            return Set.of("FSET", "NORM", "PROT");
        }
        if (field.startsWith("TRTYPD")) {
            return Set.of("FSET", "NORM", "UNPROT");
        }
        return switch (field) {
            case "TRNNAME" -> Set.of("ASKIP", "FSET", "NORM");
            case "TRTYPE", "TRDESC" -> Set.of("FSET", "NORM", "UNPROT");
            case "INFOMSG" -> Set.of("PROT");
            case "ERRMSG" -> Set.of("ASKIP", "BRT", "FSET");
            default -> Set.of("ASKIP", "NORM");
        };
    }

    /** COLOR of each named field in COTRTLI.bms; PAGENO has none. */
    static String defaultColor(String field) {
        if (field.startsWith("TRTSEL") || field.startsWith("TRTTYP") || field.startsWith("TRTYPD")) {
            return "DEFAULT";
        }
        return switch (field) {
            case "TRNNAME", "CURDATE", "PGMNAME", "CURTIME" -> "BLUE";
            case "TITLE01", "TITLE02" -> "YELLOW";
            case "TRTYPE", "TRDESC" -> "GREEN";
            case "INFOMSG" -> "NEUTRAL";
            case "ERRMSG" -> "RED";
            default -> null;
        };
    }

    /**
     * DFHBMSCA colour constants. 2100-SCREEN-INIT moves the attribute constant DFHBMDAR into the
     * colour byte INFOMSGC, which is not a colour value; the map default colour is reported.
     */
    static String colorName(String constant, String field) {
        return switch (constant) {
            case "DFHRED" -> "RED";
            case "DFHBLUE" -> "BLUE";
            case "DFHNEUTR" -> "NEUTRAL";
            default -> defaultColor(field);
        };
    }
}
