package com.example.modernization.poc.cotrtupc;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import com.example.modernization.facade.CicsContract;
import com.example.modernization.facade.CicsContract.CicsProgram;
import com.example.modernization.facade.CicsContract.FieldOut;
import com.example.modernization.facade.CicsContract.Request;
import com.example.modernization.facade.CicsContract.Response;
import com.example.modernization.poc.db.Db2SqlCodes;
import com.example.modernization.shared.record.CardDemoCommArea;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * COTRTUPC (app/app-transaction-type-db2/cbl/COTRTUPC.cbl), transaction CTTU: maintain one
 * transaction type. Same order of operations as the legacy program; each method names the
 * paragraph it comes from. Suspected defects are reproduced, not fixed (migrated/notes/COTRTUPC.md).
 *
 * <p>Strings model fixed-width COBOL fields: space padded, and {@code '\0'} for LOW-VALUES.
 * {@code programState} carries WS-THIS-PROGCOMMAREA under the COBOL data names.
 */
@Component
public class CotrtupcProgram implements CicsProgram {
    public static final String PROGRAM_ID = "COTRTUPC";
    public static final String TRANSACTION_ID = "CTTU";
    public static final String MAPSET = "COTRTUP";
    public static final String MAP = "CTRTUPA";
    static final String ADMIN_PGM = "COADM01C";
    static final String ADMIN_TRANID = "CA00";
    static final String LIST_PGM = "COTRTLIC";

    /** COTTL01Y. */
    static final String TITLE01 = "      AWS Mainframe Modernization       ";
    static final String TITLE02 = "              CardDemo                  ";

    /** programState keys: WS-THIS-PROGCOMMAREA. */
    public static final String CHANGE_ACTION = "TTUP-CHANGE-ACTION";
    public static final String OLD_TYPE = "TTUP-OLD-TTYP-TYPE";
    public static final String OLD_DESC = "TTUP-OLD-TTYP-TYPE-DESC";
    public static final String NEW_TYPE = "TTUP-NEW-TTYP-TYPE";
    public static final String NEW_DESC = "TTUP-NEW-TTYP-TYPE-DESC";

    static final char LOW = '\0';

    // WS-RETURN-MSG condition values
    static final String MSG_INVALID_KEY = "Invalid Key pressed. ";
    static final String MSG_RECORD_NOT_FOUND = "No record found for this key in database";
    static final String MSG_NO_SEARCH_CRITERIA = "No input received";
    static final String MSG_NO_CHANGES_DETECTED = "No change detected with respect to values fetched.";
    static final String MSG_COULD_NOT_LOCK = "Could not lock record for update";
    static final String MSG_DATA_CHANGED = "Record changed by some one else. Please review";
    static final String MSG_UPDATE_CANCELLED = "Update was cancelled";
    static final String MSG_TABLE_UPDATE_FAILED = "Update of record failed";
    static final String MSG_RECORD_DELETE_FAILED = "Delete of record failed";
    static final String MSG_DELETE_CANCELLED = "Delete was cancelled";
    static final String MSG_INVALID_KEY_PRESSED = "Invalid key pressed";

    // WS-INFO-MSG condition values
    static final String INFO_SEARCH = "Enter transaction type to be maintained";
    static final String INFO_CREATE_NEW = "Press F05 to add. F12 to cancel";
    static final String INFO_DELETE_CONFIRM = "Delete this record ? Press F4 to confirm";
    static final String INFO_DELETE_SUCCESS = "Delete successful.";
    static final String INFO_CHANGES = "Update transaction type details shown.";
    static final String INFO_NEWDATA = "Enter new transaction type details.";
    static final String INFO_CONFIRMATION = "Changes validated.Press F5 to save";
    static final String INFO_UPDATE_SUCCESS = "Changes committed to database";
    static final String INFO_FAILURE = "Changes unsuccessful";

    static final String UNEXPECTED_DATA_SCENARIO = "UNEXPECTED DATA SCENARIO";

    /** DFHBMSCA attribute constants as BMS words. */
    static final Set<String> DFHBMPRF = words("PROT", "NORM", "FSET");
    static final Set<String> DFHBMFSE = words("UNPROT", "NORM", "FSET");
    static final Set<String> DFHBMDAR = words("UNPROT", "DRK");
    static final Set<String> DFHBMASB = words("ASKIP", "BRT");

    private final CotrtupcDao dao;
    private final Clock clock;

    @Autowired
    public CotrtupcProgram(CotrtupcDao dao, ObjectProvider<Clock> clock) {
        this(dao, clock.getIfAvailable(Clock::systemDefaultZone));
    }

    public CotrtupcProgram(CotrtupcDao dao, Clock clock) {
        this.dao = dao;
        this.clock = clock;
    }

    @Override
    public String programId() {
        return PROGRAM_ID;
    }

    @Override
    public String transactionId() {
        return TRANSACTION_ID;
    }

    @Override
    public Response handle(Request request) {
        Task task = new Task(request);
        try {
            return task.main();
        } catch (Abend abend) {
            return abend.response;
        } catch (RuntimeException e) {
            // EXEC CICS HANDLE ABEND LABEL(ABEND-ROUTINE): ABEND-MSG is still its initial spaces.
            return abendRoutine(" ".repeat(72));
        }
    }

    /** ABEND-ROUTINE: SEND FROM(ABEND-DATA), HANDLE ABEND CANCEL, ABEND ABCODE(ABEND-CODE). */
    @BusinessRule("BR-COTRTUPC-038")
    static Response abendRoutine(String abendMsg) {
        String msg = abendMsg;
        if (isLow(msg)) {
            msg = Cobol.pic("UNEXPECTED ABEND OCCURRED.", 72);
        }
        String culprit = PROGRAM_ID;
        String code = "9999";
        String abendData = Cobol.pic(code, 4) + Cobol.pic(culprit, 8) + " ".repeat(50) + Cobol.pic(msg, 72);
        return Response.builder().text(abendData).abend(code).build();
    }

    private static final class Abend extends RuntimeException {
        final transient Response response;

        Abend(Response response) {
            super(null, null, false, false);
            this.response = response;
        }
    }

    /** One CICS task: the program's working storage lives only for one interaction. */
    private final class Task {
        private final Request req;

        // CC-WORK-AREA
        private String ccardAid = "     ";

        // CARDDEMO-COMMAREA
        private CardDemoCommArea ca;

        // WS-THIS-PROGCOMMAREA
        private char changeAction = LOW;
        private String oldType = low(2);
        private String oldDesc = low(50);
        private String newType = low(2);
        private String newDesc = low(50);

        // WS-MISC-STORAGE
        private String editVariableName;
        private String editAlphanumOnly;
        private int editAlphanumLength;
        private char editAlphanumFlags;
        private String dispSqlcode;
        private String stringOut;
        private char dataChangedFlag;
        private char inputFlag;
        private char pfkFlag;
        private char editTtypFlag;
        private char editDescFlag;
        private char readFlag;
        private String infoMsg;
        private String returnMsg;

        // SQLCA and DCLTRANSACTION-TYPE
        private int sqlcode;
        private String sqlerrm = "\0\0" + " ".repeat(70);
        private String dclTrType = "  ";
        private int dclTrDescLen;
        private String dclTrDescText = " ".repeat(50);

        // CTRTUPAI / CTRTUPAO
        private String trtypcdi;
        private String trtydsci;
        private MapOut out;
        private Map<String, FieldOut> sentFields;

        Task(Request req) {
            this.req = req;
        }

        // ------------------------------------------------------------------ 0000-MAIN

        @BusinessRule({"BR-COTRTUPC-003", "BR-COTRTUPC-041"})
        Response main() {
            ccardAid = "     ";
            initializeMiscStorage();
            setReturnMsgOff();
            storePassedData();
            storePfKey();
            pfkFlag = '1';
            checkPfKeys();

            // Simulate initial entry: WHEN clauses without statements share the next action.
            if ((aid("PFK12") && (is('S') || is('R') || is('X')))
                    || is('C')
                    || changesFailed()
                    || (is('B') && (isLow(oldType + oldDesc) || isSpaces(oldType + oldDesc)))
                    || is('7')
                    || is('6')) {
                ca = ca.withPgmContext(CardDemoCommArea.PGM_ENTER);
                changeAction = LOW;
            }

            if (aid("PFK03")) {
                return exitToCaller();
            }
            if ((!pgmReenter() && cobolEquals(ca.fromProgram(), ADMIN_PGM))
                    || (!pgmReenter() && cobolEquals(ca.fromProgram(), LIST_PGM))
                    || (pgmEnter() && detailsNotFetched())) {
                return showSearchScreen();
            }
            if (aid("PFK04") && is('9')) {
                return confirmedDelete();
            }
            if (aid("PFK04") && is('S')) {
                return askDeleteConfirmation();
            }
            if (aid("PFK05") && is('X')) {
                return startNewRecord();
            }
            if (aid("PFK05") && is('N')) {
                return saveChanges();
            }
            if (aid("PFK12") && (is('N') || is('9') || is('S'))) {
                return cancelAction();
            }
            if (isReturnMsg(MSG_INVALID_KEY_PRESSED)) {
                sendMap();
                return commonReturn();
            }
            processInputs();
            decideAction();
            sendMap();
            return commonReturn();
        }

        /** 0000-MAIN "Store passed data if any". */
        @BusinessRule("BR-COTRTUPC-001")
        void storePassedData() {
            CardDemoCommArea passed = req.commarea();
            if (passed == null
                    || (cobolEquals(passed.fromProgram(), ADMIN_PGM) && passed.pgmContext() != CardDemoCommArea.PGM_REENTER)
                    || (cobolEquals(passed.fromProgram(), LIST_PGM) && passed.pgmContext() != CardDemoCommArea.PGM_REENTER)) {
                ca = CardDemoCommArea.initial();
                initializeProgCommarea();
                ca = ca.withPgmContext(CardDemoCommArea.PGM_ENTER);
                changeAction = LOW;
            } else {
                ca = passed;
                Map<String, Object> state = req.programState() == null ? Map.of() : req.programState();
                String action = (String) state.get(CHANGE_ACTION);
                changeAction = action == null || action.isEmpty() ? LOW : action.charAt(0);
                oldType = field((String) state.get(OLD_TYPE), 2);
                oldDesc = field((String) state.get(OLD_DESC), 50);
                newType = field((String) state.get(NEW_TYPE), 2);
                newDesc = field((String) state.get(NEW_DESC), 50);
            }
        }

        /** WHEN CCARD-AID-PFK03: XCTL to the caller or the admin menu. */
        @BusinessRule({"BR-COTRTUPC-004", "BR-COTRTUPC-042"})
        Response exitToCaller() {
            String toTranId = lowOrSpaces(ca.fromTranId()) ? ADMIN_TRANID : ca.fromTranId();
            String toProgram = lowOrSpaces(ca.fromProgram()) ? ADMIN_PGM : ca.fromProgram();
            ca = ca.withTo(toTranId, toProgram)
                    .withFrom(TRANSACTION_ID, PROGRAM_ID)
                    .withUserType(CardDemoCommArea.USER_TYPE_ADMIN)
                    .withPgmContext(CardDemoCommArea.PGM_ENTER)
                    .withLastMap(Cobol.pic(MAP, 7), Cobol.pic(MAPSET + " ", 7));
            // EXEC CICS SYNCPOINT: every statement of this program has already been committed.
            return Response.builder().xctl(toProgram.stripTrailing()).commarea(ca).build();
        }

        /** WHEN fresh entry: clear the screen and the saved context, ask for the search key. */
        @BusinessRule({"BR-COTRTUPC-001", "BR-COTRTUPC-002", "BR-COTRTUPC-003", "BR-COTRTUPC-043"})
        Response showSearchScreen() {
            initializeProgCommarea();
            initializeMiscStorage();
            ca = ca.withAccount(0L, ca.acctStatus(), ca.cardNum());
            sendMap();
            ca = ca.withPgmContext(CardDemoCommArea.PGM_REENTER);
            changeAction = LOW;
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK04 AND TTUP-CONFIRM-DELETE. */
        @BusinessRule("BR-COTRTUPC-034")
        Response confirmedDelete() {
            changeAction = '8';
            deleteProcessing();
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK04 AND TTUP-SHOW-DETAILS. */
        @BusinessRule("BR-COTRTUPC-033")
        Response askDeleteConfirmation() {
            changeAction = '9';
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK05 AND TTUP-DETAILS-NOT-FOUND. */
        @BusinessRule("BR-COTRTUPC-019")
        Response startNewRecord() {
            changeAction = 'R';
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK05 AND TTUP-CHANGES-OK-NOT-CONFIRMED: saves the values kept from the last interaction. */
        @BusinessRule({"BR-COTRTUPC-025", "BR-COTRTUPC-027"})
        Response saveChanges() {
            writeProcessing();
            sendMap();
            return commonReturn();
        }

        /** WHEN CCARD-AID-PFK12 AND (changes pending, delete pending or details shown). */
        @BusinessRule({"BR-COTRTUPC-026", "BR-COTRTUPC-037"})
        Response cancelAction() {
            readFlag = '1';
            decideAction();
            sendMap();
            return commonReturn();
        }

        /** COMMON-RETURN: EXEC CICS RETURN TRANSID(CTTU) COMMAREA(WS-COMMAREA). */
        @BusinessRule("BR-COTRTUPC-041")
        Response commonReturn() {
            Map<String, Object> state = new LinkedHashMap<>();
            state.put(CHANGE_ACTION, String.valueOf(changeAction));
            state.put(OLD_TYPE, oldType);
            state.put(OLD_DESC, oldDesc);
            state.put(NEW_TYPE, newType);
            state.put(NEW_DESC, newDesc);
            CicsContract.Builder b = Response.builder()
                    .nextTransactionId(TRANSACTION_ID)
                    .map(MAPSET, MAP)
                    .commarea(ca)
                    .programState(state);
            sentFields.forEach(b::field);
            return b.build();
        }

        // ------------------------------------------------------------------ 0001-CHECK-PFKEYS

        @BusinessRule("BR-COTRTUPC-005")
        void checkPfKeys() {
            if (aid("PFK03")
                    || (aid("ENTER") && !is('9'))
                    || (aid("PFK04") && (is('S') || is('9')))
                    || (aid("PFK05") && (is('N') || is('X') || deleteInProgress()))
                    || (aid("PFK12") && (is('N') || is('S') || is('X') || is('9') || is('R')))) {
                pfkFlag = '0';
            } else {
                pfkFlag = '1';
                if (returnMsgOff()) {
                    setReturnMsg(MSG_INVALID_KEY_PRESSED);
                }
            }
        }

        // ------------------------------------------------------------------ 1000-PROCESS-INPUTS

        void processInputs() {
            receiveMap();
            storeMapInNew();
            editMapInputs();
        }

        /** 1100-RECEIVE-MAP: a field the terminal did not send arrives as LOW-VALUES. RESP is not checked. */
        void receiveMap() {
            trtypcdi = field(req.field("TRTYPCD"), 2);
            trtydsci = field(req.field("TRTYDSC"), 50);
        }

        /** 1150-STORE-MAP-IN-NEW. */
        @BusinessRule({"BR-COTRTUPC-008", "BR-COTRTUPC-016"})
        void storeMapInNew() {
            if (is('X') && !aid("PFK05") && cobolEquals(trim(trtypcdi), newType)) {
                return;
            }
            newType = "  ";
            newDesc = " ".repeat(50);
            if (cobolEquals(trtypcdi, "*") || isSpaces(trtypcdi)) {
                newType = low(2);
            } else {
                newType = Cobol.pic(trim(trtypcdi), 2);
            }
            if (cobolEquals(trtydsci, "*") || isSpaces(trtydsci)) {
                newDesc = low(50);
            } else {
                newDesc = Cobol.pic(trim(trtydsci), 50);
            }
        }

        /** 1200-EDIT-MAP-INPUTS. */
        @BusinessRule({"BR-COTRTUPC-013", "BR-COTRTUPC-016", "BR-COTRTUPC-018", "BR-COTRTUPC-020", "BR-COTRTUPC-025"})
        void editMapInputs() {
            inputFlag = '0';
            if (is('X') && cobolEquals(trim(trtypcdi), newType)) {
                if (!aid("PFK05")) {
                    changeAction = LOW;
                }
                editTtypFlag = LOW;
                return;
            }

            if (!(is('R') || is('N'))) {
                editTranType();
                if (editTtypFlag == 'B') {
                    if (returnMsgOff()) {
                        setReturnMsg(MSG_NO_SEARCH_CRITERIA);
                    }
                    changeAction = LOW;
                    return;
                }
                if (editTtypFlag == '0') {
                    changeAction = 'K';
                    changeAction = LOW;
                    return;
                }
                if (detailsNotFetched()) {
                    return;
                }
            }
            editTtypFlag = LOW;

            compareOldNew();
            if (dataChangedFlag == '0' || is('N') || is('C')) {
                editDescFlag = LOW;
                return;
            }

            changeAction = 'E';
            editVariableName = "Transaction Desc";
            editAlphanumOnly = Cobol.pic(newDesc, 256);
            editAlphanumLength = 50;
            editAlphanumReqd();
            editDescFlag = editAlphanumFlags;

            if (inputFlag != '1') {
                changeAction = 'N';
            }
        }

        /** 1205-COMPARE-OLD-NEW: case-insensitive, trimmed comparison with the fetched values. */
        @BusinessRule("BR-COTRTUPC-020")
        void compareOldNew() {
            dataChangedFlag = '0';
            String newTrim = trim(newDesc);
            String oldTrim = trim(oldDesc);
            if (cobolEquals(upper(newType), upper(oldType))
                    && cobolEquals(upper(newTrim), upper(oldTrim))
                    && newTrim.length() == oldTrim.length()) {
                if (returnMsgOff()) {
                    setReturnMsg(MSG_NO_CHANGES_DETECTED);
                }
            } else {
                if (returnMsgOff()) {
                    dataChangedFlag = '1';
                }
            }
        }

        /** 1210-EDIT-TRANTYPE: validate, then keep the unsigned 2-digit whole value (PIC 9(02)). */
        @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-010", "BR-COTRTUPC-011", "BR-COTRTUPC-012"})
        void editTranType() {
            editTtypFlag = '0';
            editVariableName = "Tran Type code";
            editAlphanumOnly = Cobol.pic(newType, 256);
            editAlphanumLength = 2;
            editNumReqd();
            editTtypFlag = editAlphanumFlags;

            if (editTtypFlag == LOW) {
                BigDecimal value = numval(newType);
                long whole = value.abs().toBigInteger().mod(java.math.BigInteger.valueOf(100)).longValue();
                String alnum2 = String.format("%02d", whole);
                newType = alnum2;
            }
        }

        /** 1230-EDIT-ALPHANUM-REQD. */
        @BusinessRule({"BR-COTRTUPC-021", "BR-COTRTUPC-022", "BR-COTRTUPC-023"})
        void editAlphanumReqd() {
            editAlphanumFlags = '0';
            String v = editAlphanumOnly.substring(0, editAlphanumLength);
            if (isLow(v) || isSpaces(v) || trim(v).isEmpty()) {
                inputFlag = '1';
                editAlphanumFlags = 'B';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " must be supplied.");
                }
                return;
            }
            StringBuilder converted = new StringBuilder(v.length());
            for (char c : v.toCharArray()) {
                boolean alnum = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
                converted.append(alnum ? ' ' : c);
            }
            if (!trim(converted.toString()).isEmpty()) {
                inputFlag = '1';
                editAlphanumFlags = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " can have numbers or alphabets only.");
                }
                return;
            }
            editAlphanumFlags = LOW;
        }

        /** 1245-EDIT-NUM-REQD: FUNCTION TEST-NUMVAL accepts signs and a decimal point. */
        @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-010", "BR-COTRTUPC-011", "BR-COTRTUPC-023"})
        void editNumReqd() {
            editAlphanumFlags = '0';
            String v = editAlphanumOnly.substring(0, editAlphanumLength);
            if (isLow(v) || isSpaces(v) || trim(v).isEmpty()) {
                inputFlag = '1';
                editAlphanumFlags = 'B';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " must be supplied.");
                }
                return;
            }
            if (numval(v) == null) {
                inputFlag = '1';
                editAlphanumFlags = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " must be numeric.");
                }
                return;
            }
            if (numval(v).signum() == 0) {
                inputFlag = '1';
                editAlphanumFlags = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, trim(editVariableName) + " must not be zero.");
                }
                return;
            }
            editAlphanumFlags = LOW;
        }

        // ------------------------------------------------------------------ 2000-DECIDE-ACTION

        @BusinessRule({"BR-COTRTUPC-013", "BR-COTRTUPC-014", "BR-COTRTUPC-016", "BR-COTRTUPC-017",
                "BR-COTRTUPC-024", "BR-COTRTUPC-026", "BR-COTRTUPC-037", "BR-COTRTUPC-038"})
        void decideAction() {
            if (detailsNotFetched() || aid("PFK12")) {
                if (editTtypFlag == LOW) {
                    setReturnMsgOff();
                    readTranType();
                    if (readFlag == '1') {
                        changeAction = 'S';
                    } else {
                        changeAction = 'X';
                    }
                } else if (is('9')) {
                    setReturnMsg(MSG_DELETE_CANCELLED);
                    changeAction = LOW;
                } else if (is('N')) {
                    setReturnMsg(MSG_UPDATE_CANCELLED);
                    changeAction = 'B';
                } else {
                    changeAction = LOW;
                }
            } else if (is('9') && aid("PFK12")) {
                changeAction = '9';
            } else if (is('S')) {
                if (inputFlag == '1' || isReturnMsg(MSG_NO_CHANGES_DETECTED) || isReturnMsg(MSG_INVALID_KEY)) {
                    // CONTINUE
                } else {
                    changeAction = 'N';
                }
            } else if (is('E')) {
                // CONTINUE
            } else if (is('B')) {
                changeAction = 'E';
            } else if (is('K')) {
                // CONTINUE
            } else if (aid("PFK05") && is('X')) {
                changeAction = 'R';
            } else if (is('N')) {
                // CONTINUE
            } else if (is('C')) {
                changeAction = 'S';
                if (lowOrSpaces(ca.fromTranId())) {
                    ca = ca.withAccount(0L, String.valueOf(LOW), 0L);
                }
            } else {
                // ABEND-CODE '0001' is overwritten with '9999' by ABEND-ROUTINE.
                throw new Abend(abendRoutine(Cobol.pic(UNEXPECTED_DATA_SCENARIO, 72)));
            }
        }

        // ------------------------------------------------------------------ 3000-SEND-MAP

        void sendMap() {
            screenInit();
            setupScreenVars();
            setupInfoMsg();
            setupScreenAttrs();
            setupInfoMsgAttrs();
            setupPfKeyAttrs();
            sendScreen();
        }

        /** 3100-SCREEN-INIT. */
        @BusinessRule("BR-COTRTUPC-039")
        void screenInit() {
            out = new MapOut();
            LocalDateTime now = LocalDateTime.now(clock);
            out.title01 = TITLE01;
            out.title02 = TITLE02;
            out.trnname = TRANSACTION_ID;
            out.pgmname = PROGRAM_ID;
            out.curdate = String.format("%02d/%02d/%02d", now.getMonthValue(), now.getDayOfMonth(), now.getYear() % 100);
            out.curtime = String.format("%02d:%02d:%02d", now.getHour(), now.getMinute(), now.getSecond());
        }

        /** 3200-SETUP-SCREEN-VARS. */
        @BusinessRule({"BR-COTRTUPC-002", "BR-COTRTUPC-015", "BR-COTRTUPC-024"})
        void setupScreenVars() {
            if (pgmEnter()) {
                return;
            }
            if (detailsNotFetched()) {
                out.trtypcd = low(2);
                out.trtypcd = low(2);
            } else if (is('S') || is('9') || is('6') || is('7') || is('B')) {
                newType = "  ";
                newDesc = " ".repeat(50);
                showOriginalValues();
            } else if (changesMade() || is('E') || is('X') || is('K') || is('R') || is('C')) {
                out.trtypcd = newType;
                out.trtydsc = newDesc;
            } else {
                newType = "  ";
                newDesc = " ".repeat(50);
                showOriginalValues();
            }
        }

        /** 3202-SHOW-ORIGINAL-VALUES. */
        void showOriginalValues() {
            editDescFlag = LOW;
            out.trtypcd = oldType;
            out.trtydsc = oldDesc;
        }

        /** 3250-SETUP-INFOMSG, including the centring of the information line. */
        @BusinessRule({"BR-COTRTUPC-015", "BR-COTRTUPC-016", "BR-COTRTUPC-019", "BR-COTRTUPC-024",
                "BR-COTRTUPC-025", "BR-COTRTUPC-033", "BR-COTRTUPC-034", "BR-COTRTUPC-039"})
        void setupInfoMsg() {
            boolean backedOutNew = is('B') && lowOrSpaces(oldType);
            if (pgmEnter()) {
                setInfoMsg(INFO_SEARCH);
            } else if (detailsNotFetched() || is('K')) {
                setInfoMsg(INFO_SEARCH);
            } else if (is('X')) {
                setInfoMsg(INFO_CREATE_NEW);
            } else if (is('S') || backedOutNew) {
                setInfoMsg(INFO_SEARCH);
            } else if (is('B') || is('E')) {
                setInfoMsg(INFO_CHANGES);
            } else if (is('9')) {
                setInfoMsg(INFO_DELETE_CONFIRM);
            } else if (is('6')) {
                setInfoMsg(INFO_FAILURE);
            } else if (is('7')) {
                setInfoMsg(INFO_DELETE_SUCCESS);
            } else if (is('R')) {
                setInfoMsg(INFO_NEWDATA);
            } else if (is('N')) {
                setInfoMsg(INFO_CONFIRMATION);
            } else if (is('C')) {
                setInfoMsg(INFO_UPDATE_SUCCESS);
            } else if (is('L')) {
                setInfoMsg(INFO_FAILURE);
            } else if (is('F')) {
                setInfoMsg(INFO_FAILURE);
            } else if (noInfoMessage()) {
                setInfoMsg(INFO_SEARCH);
            }

            int stringLen = trim(infoMsg).length();
            int stringMid = (infoMsg.length() - stringLen) / 2 + 1;
            if (stringLen > 0) {
                stringOut = stringOut.substring(0, stringMid - 1) + infoMsg.substring(0, stringLen)
                        + stringOut.substring(stringMid - 1 + stringLen);
            }
            out.infomsg = stringOut;
            out.errmsg = returnMsg;
        }

        /** 3300-SETUP-SCREEN-ATTRS, including COPY CSSETATY for the description. */
        @BusinessRule({"BR-COTRTUPC-009", "BR-COTRTUPC-013", "BR-COTRTUPC-015", "BR-COTRTUPC-016",
                "BR-COTRTUPC-019", "BR-COTRTUPC-024", "BR-COTRTUPC-025", "BR-COTRTUPC-033", "BR-COTRTUPC-036"})
        void setupScreenAttrs() {
            // 3310-PROTECT-ALL-ATTRS
            out.trtypcdA = DFHBMPRF;
            out.trtydscA = DFHBMPRF;
            out.infomsgA = DFHBMPRF;

            boolean backedOutNew = is('B') && lowOrSpaces(oldType);
            if (detailsNotFetched() || is('K') || is('X') || backedOutNew) {
                out.trtypcdA = DFHBMFSE;
            } else if (is('S') || is('E') || is('R') || is('B')) {
                // 3320-UNPROTECT-FEW-ATTRS
                out.trtydscA = DFHBMFSE;
                out.infomsgA = DFHBMPRF;
            } else if (is('N') || is('C') || deleteInProgress()) {
                // keep all fields protected
            } else {
                out.trtypcdA = DFHBMFSE;
            }

            if (detailsNotFetched() || is('X') || is('K') || editTtypFlag == '0' || editTtypFlag == 'B'
                    || is('C') || backedOutNew) {
                out.trtypcdCursor = true;
            } else if (is('R') || isReturnMsg(MSG_NO_CHANGES_DETECTED) || editDescFlag == '0' || editDescFlag == 'B'
                    || changesMade() || is('B') || is('S')) {
                out.trtydscCursor = true;
            } else {
                out.trtypcdCursor = true;
            }

            if (editTtypFlag == '0' || is('6')) {
                out.trtypcdC = "RED";
            }
            if (editTtypFlag == 'B' && pgmReenter()) {
                out.trtypcd = Cobol.pic("*", 2);
                out.trtypcdC = "RED";
            }
            if (detailsNotFetched() || is('X') || is('K') || editTtypFlag == 'B' || editTtypFlag == '0') {
                return;
            }

            if ((editDescFlag == '0' || editDescFlag == 'B') && pgmReenter()) {
                out.trtydscC = "RED";
                if (editDescFlag == 'B') {
                    out.trtydsc = Cobol.pic("*", 50);
                }
            }
        }

        /** 3390-SETUP-INFOMSG-ATTRS. */
        @BusinessRule("BR-COTRTUPC-039")
        void setupInfoMsgAttrs() {
            out.infomsgA = noInfoMessage() ? DFHBMDAR : DFHBMASB;
        }

        /** 3391-SETUP-PFKEY-ATTRS. */
        @BusinessRule({"BR-COTRTUPC-006", "BR-COTRTUPC-033"})
        void setupPfKeyAttrs() {
            out.fkeysA = is('9') ? DFHBMDAR : DFHBMASB;
            if (is('S') || is('9')) {
                out.fkey04A = DFHBMASB;
            }
            if (is('N') || is('X')) {
                out.fkey05A = DFHBMASB;
            }
            if (is('N') || is('S') || is('X') || is('9') || is('R')) {
                out.fkey12A = DFHBMASB;
            }
        }

        /** 3400-SEND-SCREEN: SEND MAP ... CURSOR ERASE FREEKB. */
        void sendScreen() {
            sentFields = out.render();
        }

        // ------------------------------------------------------------------ 9000-9800 database

        /** 9000-READ-TRANTYPE. */
        @BusinessRule("BR-COTRTUPC-014")
        void readTranType() {
            oldType = "  ";
            oldDesc = " ".repeat(50);
            infoMsg = " ".repeat(40);
            getTransactionType();
            if (editTtypFlag == '0') {
                return;
            }
            storeFetchedData();
        }

        /** 9100-GET-TRANSACTION-TYPE. */
        @BusinessRule({"BR-COTRTUPC-014", "BR-COTRTUPC-016", "BR-COTRTUPC-017", "BR-COTRTUPC-040"})
        void getTransactionType() {
            dclTrType = newType;
            CotrtupcDao.Outcome o = dao.select(dclTrType);
            sqlca(o);
            if (o.row() != null) {
                dclTrType = Cobol.pic(o.row().trType(), 2);
                String text = o.row().description() == null ? "" : o.row().description();
                dclTrDescLen = text.length();
                dclTrDescText = Cobol.pic(text, 50);
            }
            dispSqlcode = Cobol.floatingMinus(sqlcode, 5);

            if (sqlcode == Db2SqlCodes.OK) {
                readFlag = '1';
            } else if (sqlcode == Db2SqlCodes.NOT_FOUND) {
                inputFlag = '1';
                editTtypFlag = '0';
                if (returnMsgOff()) {
                    setReturnMsg(MSG_RECORD_NOT_FOUND);
                }
            } else if (sqlcode < 0) {
                inputFlag = '1';
                editTtypFlag = '0';
                if (returnMsgOff()) {
                    returnMsg = Cobol.stringInto(returnMsg, "Error accessing:" + " TRANSACTION_TYPE table. SQLCODE:"
                            + dispSqlcode + ":" + sqlerrm);
                }
            }
        }

        /** 9500-STORE-FETCHED-DATA. */
        @BusinessRule("BR-COTRTUPC-014")
        void storeFetchedData() {
            oldType = "  ";
            oldDesc = " ".repeat(50);
            oldType = dclTrType;
            // A zero-length VARCHAR makes the reference modification (1:0) invalid in COBOL; treated as spaces.
            oldDesc = Cobol.pic(dclTrDescLen > 0 ? dclTrDescText.substring(0, Math.min(dclTrDescLen, 50)) : "", 50);
        }

        /** 9600-WRITE-PROCESSING: update, else insert; failure detection relies on the message text. */
        @BusinessRule({"BR-COTRTUPC-027", "BR-COTRTUPC-028", "BR-COTRTUPC-029", "BR-COTRTUPC-030",
                "BR-COTRTUPC-031", "BR-COTRTUPC-032", "BR-COTRTUPC-023", "BR-COTRTUPC-040"})
        void writeProcessing() {
            dclTrType = newType;
            dclTrDescText = Cobol.pic(trim(newDesc), 50);
            dclTrDescLen = newDesc.length();

            CotrtupcDao.Outcome o = dao.update(dclTrType, dclTrDescText.substring(0, dclTrDescLen));
            sqlca(o);
            dispSqlcode = Cobol.floatingMinus(sqlcode, 5);

            if (sqlcode == Db2SqlCodes.OK) {
                // EXEC CICS SYNCPOINT: the statement is already committed.
            } else if (sqlcode == Db2SqlCodes.NOT_FOUND) {
                insertRecord();
            } else if (sqlcode == Db2SqlCodes.DEADLOCK_OR_TIMEOUT) {
                inputFlag = '1';
                if (returnMsgOff()) {
                    setReturnMsg(MSG_COULD_NOT_LOCK);
                }
            } else if (sqlcode < 0) {
                setReturnMsg(MSG_TABLE_UPDATE_FAILED);
                returnMsg = Cobol.stringInto(returnMsg, "Error updating:" + " TRANSACTION_TYPE Table. SQLCODE:"
                        + dispSqlcode + ":" + sqlerrm);
            }

            if (isReturnMsg(MSG_COULD_NOT_LOCK)) {
                changeAction = 'L';
            } else if (isReturnMsg(MSG_TABLE_UPDATE_FAILED)) {
                changeAction = 'F';
            } else if (isReturnMsg(MSG_DATA_CHANGED)) {
                changeAction = 'S';
            } else {
                changeAction = 'C';
            }
        }

        /** 9700-INSERT-RECORD: WS-DISP-SQLCODE still holds the UPDATE's +100. */
        @BusinessRule({"BR-COTRTUPC-029", "BR-COTRTUPC-031"})
        void insertRecord() {
            CotrtupcDao.Outcome o = dao.insert(dclTrType, dclTrDescText.substring(0, dclTrDescLen));
            sqlca(o);
            if (sqlcode == Db2SqlCodes.OK) {
                // EXEC CICS SYNCPOINT: the statement is already committed.
            } else {
                setReturnMsg(MSG_TABLE_UPDATE_FAILED);
                returnMsg = Cobol.stringInto(returnMsg, "Error inserting record into:"
                        + " TRANSACTION_TYPE Table. SQLCODE:" + dispSqlcode + ":" + sqlerrm);
            }
        }

        /** 9800-DELETE-PROCESSING: the -532 branch leaves the state at '8' (start delete). */
        @BusinessRule({"BR-COTRTUPC-034", "BR-COTRTUPC-035", "BR-COTRTUPC-036", "BR-COTRTUPC-040"})
        void deleteProcessing() {
            dclTrType = oldType;
            CotrtupcDao.Outcome o = dao.delete(dclTrType);
            sqlca(o);
            dispSqlcode = Cobol.floatingMinus(sqlcode, 5);

            if (sqlcode == Db2SqlCodes.OK) {
                changeAction = '7';
            } else if (sqlcode == Db2SqlCodes.PARENT_KEY_DELETE) {
                setReturnMsg(MSG_RECORD_DELETE_FAILED);
                returnMsg = Cobol.stringInto(returnMsg, "Please delete associated child records first:"
                        + "SQLCODE :" + dispSqlcode + ":" + sqlerrm + sqlerrm);
            } else {
                setReturnMsg(MSG_RECORD_DELETE_FAILED);
                changeAction = '6';
                returnMsg = Cobol.stringInto(returnMsg, "Delete failed with message:"
                        + "SQLCODE :" + dispSqlcode + ":" + sqlerrm);
            }
        }

        /** SQLCODE and SQLERRM (2-byte binary SQLERRML followed by SQLERRMC X(70)). */
        @BusinessRule("BR-COTRTUPC-040")
        void sqlca(CotrtupcDao.Outcome o) {
            sqlcode = o.sqlcode();
            sqlerrm = sqlerrm(o.sqlerrmc());
        }

        // ------------------------------------------------------------------ YYYY-STORE-PFKEY (CSSTRPFY)

        @BusinessRule("BR-COTRTUPC-007")
        void storePfKey() {
            String eibaid = req.aid() == null ? "" : req.aid();
            ccardAid = switch (eibaid) {
                case "ENTER" -> "ENTER";
                case "CLEAR" -> "CLEAR";
                case "PA1" -> "PA1  ";
                case "PA2" -> "PA2  ";
                default -> {
                    if (eibaid.matches("PF([1-9]|1[0-9]|2[0-4])")) {
                        int n = Integer.parseInt(eibaid.substring(2));
                        yield String.format("PFK%02d", n > 12 ? n - 12 : n);
                    }
                    yield ccardAid;
                }
            };
        }

        // ------------------------------------------------------------------ working-storage helpers

        /** INITIALIZE WS-MISC-STORAGE: alphanumerics to spaces (flags become neither of their 88 values). */
        void initializeMiscStorage() {
            editVariableName = " ".repeat(25);
            editAlphanumOnly = " ".repeat(256);
            editAlphanumLength = 0;
            editAlphanumFlags = ' ';
            dispSqlcode = "    0";
            stringOut = " ".repeat(40);
            dataChangedFlag = ' ';
            inputFlag = ' ';
            pfkFlag = ' ';
            editTtypFlag = ' ';
            editDescFlag = ' ';
            readFlag = ' ';
            infoMsg = " ".repeat(40);
            returnMsg = " ".repeat(75);
        }

        /** INITIALIZE WS-THIS-PROGCOMMAREA. */
        void initializeProgCommarea() {
            changeAction = ' ';
            oldType = "  ";
            oldDesc = " ".repeat(50);
            newType = "  ";
            newDesc = " ".repeat(50);
        }

        boolean aid(String key) {
            return ccardAid.equals(Cobol.pic(key, 5));
        }

        boolean is(char action) {
            return changeAction == action;
        }

        boolean detailsNotFetched() {
            return changeAction == LOW || changeAction == ' ';
        }

        boolean deleteInProgress() {
            return is('9') || is('8') || is('7') || is('6');
        }

        boolean changesMade() {
            return is('E') || is('N') || is('L') || is('F');
        }

        boolean changesFailed() {
            return is('L') || is('F');
        }

        boolean pgmEnter() {
            return ca.pgmContext() == CardDemoCommArea.PGM_ENTER;
        }

        boolean pgmReenter() {
            return ca.pgmContext() == CardDemoCommArea.PGM_REENTER;
        }

        boolean returnMsgOff() {
            return isSpaces(returnMsg);
        }

        void setReturnMsgOff() {
            returnMsg = " ".repeat(75);
        }

        void setReturnMsg(String value) {
            returnMsg = Cobol.pic(value, 75);
        }

        boolean isReturnMsg(String value) {
            return returnMsg.equals(Cobol.pic(value, 75));
        }

        void setInfoMsg(String value) {
            infoMsg = Cobol.pic(value, 40);
        }

        boolean noInfoMessage() {
            return isSpaces(infoMsg) || isLow(infoMsg);
        }
    }

    /** CTRTUPAO as sent; {@code null} attribute or colour = LOW-VALUES, so the map's ATTRB/COLOR apply. */
    private static final class MapOut {
        String trnname = low(4);
        String title01 = low(40);
        String curdate = low(8);
        String pgmname = low(8);
        String title02 = low(40);
        String curtime = low(8);
        String trtypcd = low(2);
        String trtydsc = low(50);
        String infomsg = low(45);
        String errmsg = low(78);
        Set<String> trtypcdA;
        Set<String> trtydscA;
        Set<String> infomsgA;
        Set<String> fkeysA;
        Set<String> fkey04A;
        Set<String> fkey05A;
        Set<String> fkey12A;
        String trtypcdC;
        String trtydscC;
        boolean trtypcdCursor;
        boolean trtydscCursor;

        Map<String, FieldOut> render() {
            Map<String, FieldOut> f = new LinkedHashMap<>();
            f.put("TRNNAME", field(trnname, 4, null, null, words("ASKIP", "FSET", "NORM"), null, "BLUE", false));
            f.put("TITLE01", field(title01, 40, null, null, words("ASKIP", "NORM"), null, "YELLOW", false));
            f.put("CURDATE", field(curdate, 8, "mm/dd/yy", null, words("ASKIP", "NORM"), null, "BLUE", false));
            f.put("PGMNAME", field(pgmname, 8, null, null, words("ASKIP", "NORM"), null, "BLUE", false));
            f.put("TITLE02", field(title02, 40, null, null, words("ASKIP", "NORM"), null, "YELLOW", false));
            f.put("CURTIME", field(curtime, 8, "hh:mm:ss", null, words("ASKIP", "NORM"), null, "BLUE", false));
            f.put("TRTYPCD", field(trtypcd, 2, null, trtypcdA, words("UNPROT"), trtypcdC, null, trtypcdCursor));
            f.put("TRTYDSC", field(trtydsc, 50, null, trtydscA, words("UNPROT"), trtydscC, null, trtydscCursor));
            f.put("INFOMSG", field(infomsg, 45, null, infomsgA, words("ASKIP"), null, "NEUTRAL", false));
            f.put("ERRMSG", field(errmsg, 78, null, null, words("ASKIP", "BRT", "FSET"), null, "RED", false));
            f.put("FKEYS", field(low(21), 21, "ENTER=Process F3=Exit", fkeysA, words("ASKIP", "NORM"), null, "YELLOW", false));
            f.put("FKEY04", field(low(9), 9, "F4=Delete", fkey04A, words("ASKIP", "DRK"), null, "YELLOW", false));
            f.put("FKEY05", field(low(8), 8, "F5=Save", fkey05A, words("ASKIP", "DRK"), null, "YELLOW", false));
            f.put("FKEY06", field(low(6), 6, "F6=Add", null, words("ASKIP", "DRK"), null, "YELLOW", false));
            f.put("FKEY12", field(low(10), 10, "F12=Cancel", fkey12A, words("ASKIP", "DRK"), null, "YELLOW", false));
            return f;
        }

        /** BMS: a symbolic field whose first byte is X'00' is not sent, so the map's INITIAL (if any) shows. */
        private static FieldOut field(String value, int length, String initial, Set<String> attr,
                Set<String> defaultAttr, String color, String defaultColor, boolean cursor) {
            String v = Cobol.pic(value, length);
            String shown = v.charAt(0) == LOW ? (initial == null ? "" : initial) : v;
            return new FieldOut(shown, attr == null ? defaultAttr : attr, color == null ? defaultColor : color, cursor);
        }
    }

    // ------------------------------------------------------------------ COBOL semantics helpers

    static Set<String> words(String... words) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(List.of(words)));
    }

    static String low(int n) {
        return String.valueOf(LOW).repeat(n);
    }

    static boolean isLow(String s) {
        return s.chars().allMatch(c -> c == LOW);
    }

    static boolean isSpaces(String s) {
        return s.chars().allMatch(c -> c == ' ');
    }

    static boolean lowOrSpaces(String s) {
        return s == null || isLow(s) || isSpaces(s);
    }

    /** A received or restored PIC X(n): absent means LOW-VALUES, otherwise space padded or truncated. */
    static String field(String value, int length) {
        return value == null ? low(length) : Cobol.pic(value, length);
    }

    /** FUNCTION TRIM: removes leading and trailing spaces only (not LOW-VALUES); all spaces gives "". */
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

    /** FUNCTION UPPER-CASE: a-z to A-Z only. */
    static String upper(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            b.append(c >= 'a' && c <= 'z' ? (char) (c - 32) : c);
        }
        return b.toString();
    }

    /** Alphanumeric comparison: the shorter operand is padded with spaces. */
    static boolean cobolEquals(String a, String b) {
        String x = a == null ? "" : a;
        String y = b == null ? "" : b;
        int n = Math.max(x.length(), y.length());
        return Cobol.pic(x, n).equals(Cobol.pic(y, n));
    }

    /** SQLERRM OF SQLCA: SQLERRML (binary halfword, as two raw bytes) followed by SQLERRMC PIC X(70). */
    static String sqlerrm(String errmc) {
        String text = errmc == null ? "" : errmc;
        int len = Math.min(text.length(), 70);
        return String.valueOf((char) ((len >> 8) & 0xFF)) + (char) (len & 0xFF) + Cobol.pic(text, 70);
    }

    /**
     * FUNCTION NUMVAL; {@code null} when FUNCTION TEST-NUMVAL would be non-zero. Accepted forms:
     * leading/trailing spaces, one leading sign (+ -) or one trailing sign (+ - CR DB), digits with
     * at most one decimal point and at least one digit.
     */
    static BigDecimal numval(String s) {
        int i = 0;
        int n = s.length();
        boolean negative = false;
        boolean leadingSign = false;
        while (i < n && s.charAt(i) == ' ') {
            i++;
        }
        if (i < n && (s.charAt(i) == '+' || s.charAt(i) == '-')) {
            negative = s.charAt(i) == '-';
            leadingSign = true;
            i++;
            while (i < n && s.charAt(i) == ' ') {
                i++;
            }
        }
        StringBuilder digits = new StringBuilder();
        boolean point = false;
        int digitCount = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
                digitCount++;
            } else if (c == '.' && !point) {
                digits.append(c);
                point = true;
            } else {
                break;
            }
            i++;
        }
        if (digitCount == 0) {
            return null;
        }
        while (i < n && s.charAt(i) == ' ') {
            i++;
        }
        if (!leadingSign && i < n) {
            String rest = s.substring(i);
            if (rest.startsWith("+") || rest.startsWith("-")) {
                negative = rest.charAt(0) == '-';
                i++;
            } else if (rest.regionMatches(true, 0, "CR", 0, 2) || rest.regionMatches(true, 0, "DB", 0, 2)) {
                negative = true;
                i += 2;
            }
            while (i < n && s.charAt(i) == ' ') {
                i++;
            }
        }
        if (i != n) {
            return null;
        }
        String d = digits.toString();
        if (d.startsWith(".")) {
            d = "0" + d;
        }
        if (d.endsWith(".")) {
            d = d + "0";
        }
        BigDecimal value = new BigDecimal(d);
        return negative ? value.negate() : value;
    }
}
