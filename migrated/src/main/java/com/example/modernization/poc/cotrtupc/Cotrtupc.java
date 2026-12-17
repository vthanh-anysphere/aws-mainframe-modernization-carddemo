package com.example.modernization.poc.cotrtupc;

import static com.example.modernization.poc.cotrtupc.Cobol.LOW;
import static com.example.modernization.poc.cotrtupc.Cobol.spaces;
import static com.example.modernization.poc.cotrtupc.Cobol.trim;
import static com.example.modernization.poc.cotrtupc.Cobol.x;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.common.ScreenExchange.Next;
import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.poc.cotrtupc.CotrtupcTransactionTypeRepository.Fetch;
import com.example.modernization.poc.cotrtupc.CotrtupcTransactionTypeRepository.SqlResult;
import com.example.modernization.poc.cotrtupc.CtrtupaMap.Field;
import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.record.CardDemoCommarea;
import com.example.modernization.shared.record.ScreenText;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * COTRTUPC (app/app-transaction-type-db2/cbl/COTRTUPC.cbl), CICS transaction CTTU: Transaction
 * Type maintenance. {@link #handle} runs one pseudo-conversational task: 0000-MAIN through
 * COMMON-RETURN (RETURN TRANSID CTTU), the F3 XCTL, or ABEND-ROUTINE.
 */
@Service
public class Cotrtupc {

    static final String LIT_THISPGM = "COTRTUPC";
    static final String LIT_THISTRANID = "CTTU";
    static final String LIT_THISMAPSET = "COTRTUP ";
    static final String LIT_THISMAP = "CTRTUPA";
    static final String LIT_ADMINPGM = "COADM01C";
    static final String LIT_ADMINTRANID = "CA00";
    static final String LIT_LISTTPGM = "COTRTLIC";

    static final String PROMPT_FOR_SEARCH_KEYS = "Enter transaction type to be maintained";
    static final String PROMPT_CREATE_NEW_RECORD = "Press F05 to add. F12 to cancel";
    static final String PROMPT_DELETE_CONFIRM = "Delete this record ? Press F4 to confirm";
    static final String CONFIRM_DELETE_SUCCESS = "Delete successful.";
    static final String PROMPT_FOR_CHANGES = "Update transaction type details shown.";
    static final String PROMPT_FOR_NEWDATA = "Enter new transaction type details.";
    static final String PROMPT_FOR_CONFIRMATION = "Changes validated.Press F5 to save";
    static final String CONFIRM_UPDATE_SUCCESS = "Changes committed to database";
    static final String INFORM_FAILURE = "Changes unsuccessful";

    static final String WS_INVALID_KEY = "Invalid Key pressed. ";
    static final String WS_RECORD_NOT_FOUND = "No record found for this key in database";
    static final String NO_SEARCH_CRITERIA_RECEIVED = "No input received";
    static final String NO_CHANGES_DETECTED = "No change detected with respect to values fetched.";
    static final String COULD_NOT_LOCK_REC_FOR_UPDATE = "Could not lock record for update";
    static final String DATA_WAS_CHANGED_BEFORE_UPDATE = "Record changed by some one else. Please review";
    static final String WS_UPDATE_WAS_CANCELLED = "Update was cancelled";
    static final String TABLE_UPDATE_FAILED = "Update of record failed";
    static final String RECORD_DELETE_FAILED = "Delete of record failed";
    static final String WS_DELETE_WAS_CANCELLED = "Delete was cancelled";
    static final String WS_INVALID_KEY_PRESSED = "Invalid key pressed";

    static final String ABEND_CODE = "9999";

    private static final DateTimeFormatter MM_DD_YY = DateTimeFormatter.ofPattern("MM/dd/yy");
    private static final DateTimeFormatter HH_MM_SS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final CotrtupcTransactionTypeRepository repository;
    private final Clock clock;

    public Cotrtupc(CotrtupcTransactionTypeRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public Response handle(Request request) {
        return new Task(request).run();
    }

    /**
     * YYYY-STORE-PFKEY (app/cpy/CSSTRPFY.cpy:17-82) for callers that send the raw key name:
     * PF13-PF24 act as PF1-PF12. Anything else (null for an unknown key) leaves CCARD-AID blank,
     * which every state rejects as an invalid key.
     */
    @BusinessRule("BR-COTRTUPC-002")
    public static Aid eibaid(String key) {
        if (key == null) {
            return null;
        }
        String k = key.trim().toUpperCase();
        switch (k) {
            case "ENTER":
                return Aid.ENTER;
            case "CLEAR":
                return Aid.CLEAR;
            case "PA1":
                return Aid.PA1;
            case "PA2":
                return Aid.PA2;
            default:
                break;
        }
        if (k.startsWith("PF")) {
            try {
                int n = Integer.parseInt(k.substring(2));
                if (n >= 1 && n <= 24) {
                    return Aid.valueOf("PF" + ((n - 1) % 12 + 1));
                }
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** EXEC CICS ABEND after ABEND-ROUTINE has sent ABEND-DATA. */
    private static final class AbendSignal extends RuntimeException {
        AbendSignal() {
            super(null, null, false, false);
        }
    }

    /** One CICS task: the program's WORKING-STORAGE lives here. */
    private final class Task {
        private final Request request;
        private final Aid aid;
        private CardDemoCommarea ca;
        private CotrtupcState st;

        // WS-MISC-STORAGE
        private char pfkFlag;
        private char alnumFlag;
        private char dataChangedFlag;
        private char inputFlag;
        private char ttypFlag;
        private char descFlag;
        private char foundFlag;
        private String dispSqlcode;
        private String infoMsg;
        private String returnMsg;

        // SQLCA SQLERRM and the DCLTRTYP host variables
        private String sqlerrm = Cobol.sqlerrm("");
        private String dclTrType = spaces(2);
        private String dclTrDescription = "";

        // CSMSG02Y ABEND-DATA (VALUE SPACES)
        private String abendCode = spaces(4);
        private String abendCulprit = spaces(8);
        private String abendReason = spaces(50);
        private String abendMsg = spaces(72);

        // CTRTUPAI as received
        private String trtypcdI = Cobol.lowValues(2);
        private String trtydscI = Cobol.lowValues(50);

        private CtrtupaMap out;

        Task(Request request) {
            this.request = request;
            this.aid = request.aid();
        }

        Response run() {
            try {
                return main();
            } catch (AbendSignal signal) {
                return abendRoutine();
            } catch (RuntimeException e) {
                // EXEC CICS HANDLE ABEND LABEL(ABEND-ROUTINE): ABEND-MSG is still its VALUE SPACES here
                return abendRoutine();
            }
        }

        // ---------------------------------------------------------------- 0000-MAIN

        private Response main() {
            initializeMiscStorage();
            returnMsg = spaces(75);
            loadCommarea();
            checkPfKeys();
            preReset();

            if (aid == Aid.PF3) {
                return exitToCaller();
            }
            if ((!reenter() && fromProgramIs(LIT_ADMINPGM))
                    || (!reenter() && fromProgramIs(LIT_LISTTPGM))
                    || (ca.isEnter() && notFetched())) {
                return firstTimeScreen();
            }
            if (aid == Aid.PF4 && is('9')) {
                return deleteConfirmed();
            }
            if (aid == Aid.PF4 && is('S')) {
                return askDeleteConfirmation();
            }
            if (aid == Aid.PF5 && is('X')) {
                return startNewRecord();
            }
            if (aid == Aid.PF5 && is('N')) {
                return saveConfirmed();
            }
            if (aid == Aid.PF12 && (is('N') || is('9') || is('S'))) {
                foundFlag = '1';
                decideAction();
                return sendAndReturn();
            }
            if (returnMsg.equals(x(WS_INVALID_KEY_PRESSED, 75))) {
                return sendAndReturn();
            }
            processInputs();
            decideAction();
            return sendAndReturn();
        }

        private void initializeMiscStorage() {
            pfkFlag = ' ';
            alnumFlag = ' ';
            dataChangedFlag = ' ';
            inputFlag = ' ';
            ttypFlag = ' ';
            descFlag = ' ';
            foundFlag = ' ';
            dispSqlcode = Cobol.dispSqlcode(0);
            infoMsg = spaces(40);
            returnMsg = spaces(75);
        }

        /** 0000-MAIN 366-381: fresh start (whole CARDDEMO-COMMAREA wiped) or re-entry. */
        @BusinessRule("BR-COTRTUPC-001")
        @BusinessRule("BR-COTRTUPC-020")
        private void loadCommarea() {
            boolean eibcalenZero = request.firstEntry() || request.commarea() == null;
            boolean fresh = eibcalenZero;
            if (!eibcalenZero) {
                ca = normalisedCommarea(request.commarea());
                st = request.programState() instanceof CotrtupcState s ? s.normalised() : new CotrtupcState();
                fresh = (fromProgramIs(LIT_ADMINPGM) && !reenter()) || (fromProgramIs(LIT_LISTTPGM) && !reenter());
            }
            if (fresh) {
                ca = initializedCommarea();
                st = new CotrtupcState();
                ca.pgmContext = CardDemoCommarea.PGM_ENTER;
                st.changeAction = String.valueOf(LOW);
            }
        }

        /** 0001-CHECK-PFKEYS (577-623). */
        @BusinessRule("BR-COTRTUPC-002")
        private void checkPfKeys() {
            boolean valid = aid == Aid.PF3
                    || (aid == Aid.ENTER && !is('9'))
                    || (aid == Aid.PF4 && (is('S') || is('9')))
                    || (aid == Aid.PF5 && (is('N') || is('X') || deleteInProgress()))
                    || (aid == Aid.PF12 && (is('N') || is('S') || is('X') || is('9') || is('R')));
            if (valid) {
                pfkFlag = '0';
            } else {
                pfkFlag = '1';
                if (returnMsgOff()) {
                    returnMsg = x(WS_INVALID_KEY_PRESSED, 75);
                }
            }
        }

        /** 0000-MAIN 405-419: finished outcomes and F12 on S/R/X simulate a first entry. */
        @BusinessRule("BR-COTRTUPC-019")
        @BusinessRule("BR-COTRTUPC-018")
        private void preReset() {
            if ((aid == Aid.PF12 && (is('S') || is('R') || is('X')))
                    || is('C')
                    || is('L') || is('F')
                    || (is('B') && oldDetailsBlank())
                    || is('7')
                    || is('6')) {
                ca.pgmContext = CardDemoCommarea.PGM_ENTER;
                st.changeAction = String.valueOf(LOW);
            }
        }

        /** F3 (429-460): SYNCPOINT, then XCTL to the caller or the Admin Menu with CARDDEMO-COMMAREA only. */
        @BusinessRule("BR-COTRTUPC-003")
        private Response exitToCaller() {
            ca.toTranid = blankOrLow(ca.fromTranid) ? LIT_ADMINTRANID : ca.fromTranid;
            ca.toProgram = blankOrLow(ca.fromProgram) ? LIT_ADMINPGM : ca.fromProgram;
            ca.fromTranid = LIT_THISTRANID;
            ca.fromProgram = LIT_THISPGM;
            ca.userType = CardDemoCommarea.USER_TYPE_ADMIN;
            ca.pgmContext = CardDemoCommarea.PGM_ENTER;
            ca.lastMapset = x(LIT_THISMAPSET, 7);
            ca.lastMap = x(LIT_THISMAP, 7);
            repository.syncpoint();
            return Response.xctl(ca.toProgram.stripTrailing(), ca);
        }

        /** 465-478: empty search screen, then REENTER. */
        @BusinessRule("BR-COTRTUPC-001")
        private Response firstTimeScreen() {
            st = new CotrtupcState();
            initializeMiscStorage();
            ca.acctId = 0;
            sendMap();
            ca.pgmContext = CardDemoCommarea.PGM_REENTER;
            st.changeAction = String.valueOf(LOW);
            return commonReturn();
        }

        /** 482-489: F4 on the delete confirmation. */
        @BusinessRule("BR-COTRTUPC-016")
        private Response deleteConfirmed() {
            st.changeAction = "8";
            deleteProcessing();
            return sendAndReturn();
        }

        /** 493-498: F4 on a shown type asks for confirmation. */
        @BusinessRule("BR-COTRTUPC-015")
        private Response askDeleteConfirmation() {
            st.changeAction = "9";
            return sendAndReturn();
        }

        /** 503-508: F5 on the not-found screen starts a new type. */
        @BusinessRule("BR-COTRTUPC-013")
        private Response startNewRecord() {
            st.changeAction = "R";
            return sendAndReturn();
        }

        /** 514-520: F5 saves the validated values without re-editing them. */
        @BusinessRule("BR-COTRTUPC-008")
        private Response saveConfirmed() {
            writeProcessing();
            return sendAndReturn();
        }

        private Response sendAndReturn() {
            sendMap();
            return commonReturn();
        }

        /** COMMON-RETURN (559-571): RETURN TRANSID CTTU with CARDDEMO-COMMAREA + WS-THIS-PROGCOMMAREA. */
        @BusinessRule("BR-COTRTUPC-020")
        private Response commonReturn() {
            return Response.returnTransid(LIT_THISTRANID, out.render(), ca, st);
        }

        // ---------------------------------------------------------------- 1000-PROCESS-INPUTS

        private void processInputs() {
            receiveMap();
            storeMapInNew();
            editMapInputs();
        }

        /** 1100-RECEIVE-MAP: a field not sent (absent or empty) reads as LOW-VALUES; data is blank-padded. */
        private void receiveMap() {
            trtypcdI = receivedField("TRTYPCD", 2);
            trtydscI = receivedField("TRTYDSC", 50);
        }

        private String receivedField(String name, int length) {
            Map<String, String> fields = request.fields();
            String v = fields == null ? null : fields.get(name);
            if (v == null || v.isEmpty()) {
                return Cobol.lowValues(length);
            }
            return x(v, length);
        }

        /** 1150-STORE-MAP-IN-NEW (652-688). */
        @BusinessRule("BR-COTRTUPC-014")
        private void storeMapInNew() {
            if (is('X') && aid != Aid.PF5 && Cobol.eq(trim(trtypcdI), st.newType)) {
                return;
            }
            st.newType = spaces(2);
            st.newDesc = spaces(50);
            if (Cobol.eq(trtypcdI, "*") || Cobol.isSpaces(trtypcdI)) {
                st.newType = Cobol.lowValues(2);
            } else {
                st.newType = x(trim(trtypcdI), 2);
            }
            if (Cobol.eq(trtydscI, "*") || Cobol.isSpaces(trtydscI)) {
                st.newDesc = Cobol.lowValues(50);
            } else {
                st.newDesc = x(trim(trtydscI), 50);
            }
        }

        /** 1200-EDIT-MAP-INPUTS (689-781). */
        @BusinessRule("BR-COTRTUPC-008")
        @BusinessRule("BR-COTRTUPC-014")
        @BusinessRule("BR-COTRTUPC-005")
        private void editMapInputs() {
            inputFlag = '0';
            if (is('X') && Cobol.eq(trim(trtypcdI), st.newType)) {
                if (aid != Aid.PF5) {
                    st.changeAction = String.valueOf(LOW);
                }
                ttypFlag = LOW;
                return;
            }
            if (!(is('R') || is('N'))) {
                editTranType();
                if (ttypFlag == 'B') {
                    if (returnMsgOff()) {
                        returnMsg = x(NO_SEARCH_CRITERIA_RECEIVED, 75);
                    }
                    st.changeAction = String.valueOf(LOW);
                    return;
                }
                if (ttypFlag == '0') {
                    st.changeAction = "K";
                    st.changeAction = String.valueOf(LOW);
                    return;
                }
                if (notFetched()) {
                    return;
                }
            }
            ttypFlag = LOW;
            compareOldNew();
            if (dataChangedFlag == '0' || is('N') || is('C')) {
                descFlag = LOW;
                return;
            }
            st.changeAction = "E";
            editAlphanumRequired("Transaction Desc", st.newDesc, 50);
            descFlag = alnumFlag;
            if (inputFlag != '1') {
                st.changeAction = "N";
            }
        }

        /** 1205-COMPARE-OLD-NEW (783-816): case-insensitive, trimmed. */
        @BusinessRule("BR-COTRTUPC-007")
        private void compareOldNew() {
            dataChangedFlag = '0';
            String newDesc = trim(st.newDesc);
            String oldDesc = trim(st.oldDesc);
            if (Cobol.eq(Cobol.upper(st.newType), Cobol.upper(st.oldType))
                    && Cobol.eq(Cobol.upper(newDesc), Cobol.upper(oldDesc))
                    && newDesc.length() == oldDesc.length()) {
                if (returnMsgOff()) {
                    returnMsg = x(NO_CHANGES_DETECTED, 75);
                }
            } else if (returnMsgOff()) {
                dataChangedFlag = '1';
            }
        }

        /** 1210-EDIT-TRANTYPE (820-847): required, numeric, non-zero; normalised to PIC 9(2). */
        @BusinessRule("BR-COTRTUPC-004")
        private void editTranType() {
            ttypFlag = '0';
            editNumRequired("Tran Type code", st.newType, 2);
            ttypFlag = alnumFlag;
            if (ttypFlag == LOW) {
                st.newType = Cobol.nine2(Cobol.numval(st.newType));
            }
        }

        /** 1230-EDIT-ALPHANUM-REQD (849-905): required; letters, digits and spaces only. */
        @BusinessRule("BR-COTRTUPC-005")
        private void editAlphanumRequired(String name, String value, int length) {
            String v = x(value, 256).substring(0, length);
            alnumFlag = '0';
            if (Cobol.isLowValues(v) || Cobol.isSpaces(v) || trim(v).isEmpty()) {
                inputFlag = '1';
                alnumFlag = 'B';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(name), " must be supplied.");
                }
                return;
            }
            StringBuilder converted = new StringBuilder(v.length());
            for (int i = 0; i < v.length(); i++) {
                char c = v.charAt(i);
                boolean alnum = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
                converted.append(alnum ? ' ' : c);
            }
            if (!trim(converted.toString()).isEmpty()) {
                inputFlag = '1';
                alnumFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(name), " can have numbers or alphabets only.");
                }
                return;
            }
            alnumFlag = LOW;
        }

        /** 1245-EDIT-NUM-REQD (907-976). */
        @BusinessRule("BR-COTRTUPC-004")
        private void editNumRequired(String name, String value, int length) {
            String v = x(value, 256).substring(0, length);
            alnumFlag = '0';
            if (Cobol.isLowValues(v) || Cobol.isSpaces(v) || trim(v).isEmpty()) {
                inputFlag = '1';
                alnumFlag = 'B';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(name), " must be supplied.");
                }
                return;
            }
            if (!Cobol.testNumval(v)) {
                inputFlag = '1';
                alnumFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(name), " must be numeric.");
                }
                return;
            }
            if (Cobol.numval(v).signum() == 0) {
                inputFlag = '1';
                alnumFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(name), " must not be zero.");
                }
                return;
            }
            alnumFlag = LOW;
        }

        // ---------------------------------------------------------------- 2000-DECIDE-ACTION

        /** 2000-DECIDE-ACTION (978-1085). */
        @BusinessRule("BR-COTRTUPC-006")
        @BusinessRule("BR-COTRTUPC-018")
        @BusinessRule("BR-COTRTUPC-008")
        @BusinessRule("BR-COTRTUPC-021")
        private void decideAction() {
            if (notFetched() || aid == Aid.PF12) {
                if (ttypFlag == LOW) {
                    returnMsg = spaces(75);
                    readTranType();
                    st.changeAction = foundFlag == '1' ? "S" : "X";
                } else if (is('9')) {
                    returnMsg = x(WS_DELETE_WAS_CANCELLED, 75);
                    st.changeAction = String.valueOf(LOW);
                } else if (is('N')) {
                    returnMsg = x(WS_UPDATE_WAS_CANCELLED, 75);
                    st.changeAction = "B";
                } else {
                    st.changeAction = String.valueOf(LOW);
                }
            } else if (is('9') && aid == Aid.PF12) {
                st.changeAction = "9";
            } else if (is('S')) {
                if (!(inputFlag == '1' || returnMsgIs(NO_CHANGES_DETECTED) || returnMsgIs(WS_INVALID_KEY))) {
                    st.changeAction = "N";
                }
            } else if (is('E')) {
                // edits failed: stay
            } else if (is('B')) {
                st.changeAction = "E";
            } else if (is('K')) {
                // invalid search key: stay
            } else if (aid == Aid.PF5 && is('X')) {
                st.changeAction = "R";
            } else if (is('N')) {
                // validated, not confirmed: stay
            } else if (is('C')) {
                st.changeAction = "S";
                if (blankOrLow(ca.fromTranid)) {
                    ca.acctId = 0;
                    ca.cardNum = 0;
                    ca.acctStatus = String.valueOf(LOW);
                }
            } else {
                abendCulprit = LIT_THISPGM;
                abendCode = "0001";
                abendReason = spaces(50);
                abendMsg = x("UNEXPECTED DATA SCENARIO", 72);
                throw new AbendSignal();
            }
        }

        // ---------------------------------------------------------------- 3000-SEND-MAP

        private void sendMap() {
            out = new CtrtupaMap();
            screenInit();
            setupScreenVars();
            setupInfoMsg();
            setupScreenAttrs();
            setupInfoMsgAttrs();
            setupPfKeyAttrs();
        }

        /** 3100-SCREEN-INIT (1110-1138). */
        @BusinessRule("BR-COTRTUPC-022")
        private void screenInit() {
            LocalDateTime now = LocalDateTime.now(clock);
            out.move(Field.TITLE01, ScreenText.TITLE01);
            out.move(Field.TITLE02, ScreenText.TITLE02);
            out.move(Field.TRNNAME, LIT_THISTRANID);
            out.move(Field.PGMNAME, LIT_THISPGM);
            out.move(Field.CURDATE, now.format(MM_DD_YY));
            out.move(Field.CURTIME, now.format(HH_MM_SS));
        }

        /** 3200-SETUP-SCREEN-VARS (1140-1205). */
        @BusinessRule("BR-COTRTUPC-024")
        private void setupScreenVars() {
            if (ca.isEnter()) {
                return;
            }
            if (notFetched()) {
                out.moveLowValues(Field.TRTYPCD);
                out.moveLowValues(Field.TRTYPCD);
            } else if (is('S') || is('9') || is('6') || is('7') || is('B')) {
                showOriginalValues();
            } else if (changesMade() || is('E') || is('X') || is('K') || is('R') || is('C')) {
                out.move(Field.TRTYPCD, st.newType);
                out.move(Field.TRTYDSC, st.newDesc);
            } else {
                showOriginalValues();
            }
        }

        /** INITIALIZE TTUP-NEW-DETAILS, then 3202-SHOW-ORIGINAL-VALUES. */
        private void showOriginalValues() {
            st.newType = spaces(2);
            st.newDesc = spaces(50);
            descFlag = LOW;
            out.move(Field.TRTYPCD, st.oldType);
            out.move(Field.TRTYDSC, st.oldDesc);
        }

        /** 3250-SETUP-INFOMSG (1210-1268): prompt by state, centred in 40, error line from WS-RETURN-MSG. */
        @BusinessRule("BR-COTRTUPC-022")
        private void setupInfoMsg() {
            if (ca.isEnter()) {
                infoMsg = x(PROMPT_FOR_SEARCH_KEYS, 40);
            } else if (notFetched() || is('K')) {
                infoMsg = x(PROMPT_FOR_SEARCH_KEYS, 40);
            } else if (is('X')) {
                infoMsg = x(PROMPT_CREATE_NEW_RECORD, 40);
            } else if (is('S') || (is('B') && oldTypeBlank())) {
                infoMsg = x(PROMPT_FOR_SEARCH_KEYS, 40);
            } else if (is('B') || is('E')) {
                infoMsg = x(PROMPT_FOR_CHANGES, 40);
            } else if (is('9')) {
                infoMsg = x(PROMPT_DELETE_CONFIRM, 40);
            } else if (is('6')) {
                infoMsg = x(INFORM_FAILURE, 40);
            } else if (is('7')) {
                infoMsg = x(CONFIRM_DELETE_SUCCESS, 40);
            } else if (is('R')) {
                infoMsg = x(PROMPT_FOR_NEWDATA, 40);
            } else if (is('N')) {
                infoMsg = x(PROMPT_FOR_CONFIRMATION, 40);
            } else if (is('C')) {
                infoMsg = x(CONFIRM_UPDATE_SUCCESS, 40);
            } else if (is('L') || is('F')) {
                infoMsg = x(INFORM_FAILURE, 40);
            } else if (infoMsgBlank()) {
                infoMsg = x(PROMPT_FOR_SEARCH_KEYS, 40);
            }
            out.move(Field.INFOMSG, centre(infoMsg));
            out.move(Field.ERRMSG, returnMsg);
        }

        /** WS-STRING-MID = (40 - len) / 2 + 1 into PIC 9(3): the fraction is dropped. */
        private String centre(String msg) {
            int len = trim(msg).length();
            int mid = (msg.length() - len) / 2 + 1;
            char[] buf = spaces(40).toCharArray();
            for (int i = 0; i < len; i++) {
                buf[mid - 1 + i] = msg.charAt(i);
            }
            return new String(buf);
        }

        /** 3300-SETUP-SCREEN-ATTRS (1269-1366) with CSSETATY for the description. */
        @BusinessRule("BR-COTRTUPC-023")
        @BusinessRule("BR-COTRTUPC-004")
        @BusinessRule("BR-COTRTUPC-005")
        private void setupScreenAttrs() {
            out.attribute(Field.TRTYPCD, CtrtupaMap.DFHBMPRF);
            out.attribute(Field.TRTYDSC, CtrtupaMap.DFHBMPRF);
            out.attribute(Field.INFOMSG, CtrtupaMap.DFHBMPRF);

            if (notFetched() || is('K') || is('X') || (is('B') && oldTypeBlank())) {
                out.attribute(Field.TRTYPCD, CtrtupaMap.DFHBMFSE);
            } else if (is('S') || is('E') || is('R') || is('B')) {
                out.attribute(Field.TRTYDSC, CtrtupaMap.DFHBMFSE);
                out.attribute(Field.INFOMSG, CtrtupaMap.DFHBMPRF);
            } else if (is('N') || is('C') || deleteInProgress()) {
                // all fields stay protected
            } else {
                out.attribute(Field.TRTYPCD, CtrtupaMap.DFHBMFSE);
            }

            if (notFetched() || is('X') || is('K') || ttypFlag == '0' || ttypFlag == 'B' || is('C')
                    || (is('B') && oldTypeBlank())) {
                out.cursor(Field.TRTYPCD);
            } else if (is('R') || returnMsgIs(NO_CHANGES_DETECTED) || descFlag == '0' || descFlag == 'B'
                    || changesMade() || is('B') || is('S')) {
                out.cursor(Field.TRTYDSC);
            } else {
                out.cursor(Field.TRTYPCD);
            }

            if (ttypFlag == '0' || is('6')) {
                out.color(Field.TRTYPCD, CtrtupaMap.DFHRED);
            }
            if (ttypFlag == 'B' && reenter()) {
                out.move(Field.TRTYPCD, "*");
                out.color(Field.TRTYPCD, CtrtupaMap.DFHRED);
            }
            if (notFetched() || is('X') || is('K') || ttypFlag == 'B' || ttypFlag == '0') {
                return;
            }
            if ((descFlag == '0' || descFlag == 'B') && reenter()) {
                out.color(Field.TRTYDSC, CtrtupaMap.DFHRED);
                if (descFlag == 'B') {
                    out.move(Field.TRTYDSC, "*");
                }
            }
        }

        /** 3390-SETUP-INFOMSG-ATTRS (1386-1395). */
        @BusinessRule("BR-COTRTUPC-022")
        private void setupInfoMsgAttrs() {
            out.attribute(Field.INFOMSG, infoMsgBlank() ? CtrtupaMap.DFHBMDAR : CtrtupaMap.DFHBMASB);
        }

        /** 3391-SETUP-PFKEY-ATTRS (1397-1426). */
        @BusinessRule("BR-COTRTUPC-023")
        private void setupPfKeyAttrs() {
            out.attribute(Field.FKEYS, is('9') ? CtrtupaMap.DFHBMDAR : CtrtupaMap.DFHBMASB);
            if (is('S') || is('9')) {
                out.attribute(Field.FKEY04, CtrtupaMap.DFHBMASB);
            }
            if (is('N') || is('X')) {
                out.attribute(Field.FKEY05, CtrtupaMap.DFHBMASB);
            }
            if (is('N') || is('S') || is('X') || is('9') || is('R')) {
                out.attribute(Field.FKEY12, CtrtupaMap.DFHBMASB);
            }
        }

        // ---------------------------------------------------------------- 9000 Db2 access

        /** 9000-READ-TRANTYPE (1447-1468) with 9100 and 9500. */
        @BusinessRule("BR-COTRTUPC-006")
        private void readTranType() {
            st.oldType = spaces(2);
            st.oldDesc = spaces(50);
            infoMsg = spaces(40);
            getTransactionType();
            if (ttypFlag == '0') {
                return;
            }
            st.oldType = x(dclTrType, 2);
            st.oldDesc = x(dclTrDescription, 50);
        }

        /** 9100-GET-TRANSACTION-TYPE (1469-1514). */
        @BusinessRule("BR-COTRTUPC-006")
        private void getTransactionType() {
            dclTrType = st.newType;
            Fetch fetch = repository.selectByType(dclTrType);
            SqlResult r = fetch.result();
            dispSqlcode = Cobol.dispSqlcode(r.sqlcode());
            sqlerrm = Cobol.sqlerrm(r.sqlerrmc());
            if (fetch.row() != null) {
                dclTrType = x(fetch.row().trType(), 2);
                dclTrDescription = fetch.row().trDescription() == null ? "" : fetch.row().trDescription();
            }
            if (r.sqlcode() == 0) {
                foundFlag = '1';
            } else if (r.sqlcode() == 100) {
                inputFlag = '1';
                ttypFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = x(WS_RECORD_NOT_FOUND, 75);
                }
            } else if (r.sqlcode() < 0) {
                inputFlag = '1';
                ttypFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, "Error accessing:", " TRANSACTION_TYPE table. SQLCODE:",
                            dispSqlcode, ":", sqlerrm);
                }
            }
        }

        /** 9600-WRITE-PROCESSING (1531-1595): update, insert if not found; outcome to state. */
        @BusinessRule("BR-COTRTUPC-009")
        @BusinessRule("BR-COTRTUPC-010")
        @BusinessRule("BR-COTRTUPC-011")
        private void writeProcessing() {
            dclTrType = st.newType;
            dclTrDescription = x(trim(st.newDesc), 50);
            SqlResult r = repository.updateDescription(dclTrType, dclTrDescription);
            dispSqlcode = Cobol.dispSqlcode(r.sqlcode());
            sqlerrm = Cobol.sqlerrm(r.sqlerrmc());
            if (r.sqlcode() == 0) {
                repository.syncpoint();
            } else if (r.sqlcode() == 100) {
                insertRecord();
            } else if (r.sqlcode() == -911) {
                inputFlag = '1';
                if (returnMsgOff()) {
                    returnMsg = x(COULD_NOT_LOCK_REC_FOR_UPDATE, 75);
                }
            } else if (r.sqlcode() < 0) {
                returnMsg = x(TABLE_UPDATE_FAILED, 75);
                returnMsg = Cobol.stringInto(returnMsg, "Error updating:", " TRANSACTION_TYPE Table. SQLCODE:",
                        dispSqlcode, ":", sqlerrm);
            }

            if (returnMsgIs(COULD_NOT_LOCK_REC_FOR_UPDATE)) {
                st.changeAction = "L";
            } else if (returnMsgIs(TABLE_UPDATE_FAILED)) {
                st.changeAction = "F";
            } else if (returnMsgIs(DATA_WAS_CHANGED_BEFORE_UPDATE)) {
                st.changeAction = "S";
            } else {
                st.changeAction = "C";
            }
        }

        /** 9700-INSERT-RECORD (1596-1623): WS-DISP-SQLCODE is not refreshed, so it still shows the UPDATE's +100. */
        @BusinessRule("BR-COTRTUPC-009")
        @BusinessRule("BR-COTRTUPC-012")
        private void insertRecord() {
            SqlResult r = repository.insert(dclTrType, dclTrDescription);
            sqlerrm = Cobol.sqlerrm(r.sqlerrmc());
            if (r.sqlcode() == 0) {
                repository.syncpoint();
            } else {
                returnMsg = x(TABLE_UPDATE_FAILED, 75);
                returnMsg = Cobol.stringInto(returnMsg, "Error inserting record into:",
                        " TRANSACTION_TYPE Table. SQLCODE:", dispSqlcode, ":", sqlerrm);
            }
        }

        /** 9800-DELETE-PROCESSING (1624-1666): deletes the fetched code, not the screen value. */
        @BusinessRule("BR-COTRTUPC-016")
        @BusinessRule("BR-COTRTUPC-017")
        private void deleteProcessing() {
            dclTrType = st.oldType;
            SqlResult r = repository.deleteByType(dclTrType);
            dispSqlcode = Cobol.dispSqlcode(r.sqlcode());
            sqlerrm = Cobol.sqlerrm(r.sqlerrmc());
            if (r.sqlcode() == 0) {
                st.changeAction = "7";
                repository.syncpoint();
            } else if (r.sqlcode() == -532) {
                returnMsg = x(RECORD_DELETE_FAILED, 75);
                returnMsg = Cobol.stringInto(returnMsg, "Please delete associated child records first:",
                        "SQLCODE :", dispSqlcode, ":", sqlerrm, sqlerrm);
            } else {
                returnMsg = x(RECORD_DELETE_FAILED, 75);
                st.changeAction = "6";
                returnMsg = Cobol.stringInto(returnMsg, "Delete failed with message:", "SQLCODE :",
                        dispSqlcode, ":", sqlerrm);
            }
        }

        // ---------------------------------------------------------------- ABEND-ROUTINE

        /** ABEND-ROUTINE (1675-1701): ABEND-DATA is sent raw, then ABEND ABCODE('9999'). */
        @BusinessRule("BR-COTRTUPC-021")
        private Response abendRoutine() {
            if (Cobol.isLowValues(abendMsg)) {
                abendMsg = x("UNEXPECTED ABEND OCCURRED.", 72);
            }
            abendCulprit = LIT_THISPGM;
            abendCode = ABEND_CODE;
            String abendData = x(abendCode, 4) + x(abendCulprit, 8) + x(abendReason, 50) + x(abendMsg, 72);
            return new Response(Next.ABEND, null, null, Map.of(), null, null, abendCode, abendData);
        }

        // ---------------------------------------------------------------- conditions

        private boolean is(char state) {
            return st.changeAction.charAt(0) == state;
        }

        private boolean notFetched() {
            return is(LOW) || is(' ');
        }

        private boolean deleteInProgress() {
            return is('9') || is('8') || is('7') || is('6');
        }

        private boolean changesMade() {
            return is('E') || is('N') || is('L') || is('F');
        }

        private boolean reenter() {
            return ca.pgmContext == CardDemoCommarea.PGM_REENTER;
        }

        private boolean fromProgramIs(String program) {
            return Cobol.eq(ca.fromProgram, program);
        }

        private boolean returnMsgOff() {
            return Cobol.isSpaces(returnMsg);
        }

        private boolean returnMsgIs(String text) {
            return returnMsg.equals(x(text, 75));
        }

        private boolean infoMsgBlank() {
            return Cobol.isSpaces(infoMsg) || Cobol.isLowValues(infoMsg);
        }

        private boolean oldTypeBlank() {
            return Cobol.isLowValues(st.oldType) || Cobol.isSpaces(st.oldType);
        }

        private boolean oldDetailsBlank() {
            String old = st.oldType + st.oldDesc;
            return Cobol.isLowValues(old) || Cobol.isSpaces(old);
        }
    }

    private static boolean blankOrLow(String s) {
        return Cobol.isLowValues(s) || Cobol.isSpaces(s);
    }

    /** INITIALIZE CARDDEMO-COMMAREA: alphanumerics to spaces, numerics to zero. */
    static CardDemoCommarea initializedCommarea() {
        CardDemoCommarea c = new CardDemoCommarea();
        c.fromTranid = spaces(4);
        c.fromProgram = spaces(8);
        c.toTranid = spaces(4);
        c.toProgram = spaces(8);
        c.userId = spaces(8);
        c.userType = ' ';
        c.pgmContext = 0;
        c.custId = 0;
        c.custFname = spaces(25);
        c.custMname = spaces(25);
        c.custLname = spaces(25);
        c.acctId = 0;
        c.acctStatus = spaces(1);
        c.cardNum = 0;
        c.lastMap = spaces(7);
        c.lastMapset = spaces(7);
        return c;
    }

    /** MOVE DFHCOMMAREA(1:160) TO CARDDEMO-COMMAREA: every alphanumeric at its PIC width. */
    static CardDemoCommarea normalisedCommarea(CardDemoCommarea in) {
        CardDemoCommarea c = in.copy();
        c.fromTranid = x(in.fromTranid, 4);
        c.fromProgram = x(in.fromProgram, 8);
        c.toTranid = x(in.toTranid, 4);
        c.toProgram = x(in.toProgram, 8);
        c.userId = x(in.userId, 8);
        c.custFname = x(in.custFname, 25);
        c.custMname = x(in.custMname, 25);
        c.custLname = x(in.custLname, 25);
        c.acctStatus = x(in.acctStatus, 1);
        c.lastMap = x(in.lastMap, 7);
        c.lastMapset = x(in.lastMapset, 7);
        return c;
    }
}
