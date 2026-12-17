package com.example.modernization.poc.cotrtupc;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.common.ScreenExchange.Next;
import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.shared.record.CardDemoCommarea;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CotrtupcTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T07:13:05Z"), ZoneOffset.UTC);

    static final String SEARCH_INFO = info(0, "Enter transaction type to be maintained");
    static final String NOT_FOUND_INFO = info(4, "Press F05 to add. F12 to cancel");
    static final String CHANGES_INFO = info(1, "Update transaction type details shown.");
    static final String CONFIRM_INFO = info(3, "Changes validated.Press F5 to save");
    static final String COMMITTED_INFO = info(5, "Changes committed to database");
    static final String NEWDATA_INFO = info(2, "Enter new transaction type details.");
    static final String DELETE_CONFIRM_INFO = info(0, "Delete this record ? Press F4 to confirm");
    static final String DELETED_INFO = info(11, "Delete successful.");
    static final String FAILURE_INFO = info(10, "Changes unsuccessful");

    InMemoryCotrtupcTransactionTypeRepository db;
    Cotrtupc program;
    Terminal t;

    @BeforeEach
    void setUp() {
        db = new InMemoryCotrtupcTransactionTypeRepository()
                .row("01", pad("Purchase", 50))
                .row("02", pad("Payment", 50))
                .row("03", pad("Credit", 50));
        program = new Cotrtupc(db, CLOCK);
        t = new Terminal(program);
    }

    static String pad(String s, int n) {
        return Cobol.x(s, n);
    }

    static String info(int lead, String text) {
        return pad(" ".repeat(lead) + text, 45);
    }

    static String err(String text) {
        return pad(text, 78);
    }

    static CardDemoCommarea fromAdminMenu() {
        CardDemoCommarea c = new CardDemoCommarea();
        c.fromTranid = "CA00";
        c.fromProgram = "COADM01C";
        c.userId = "ADMIN001";
        c.userType = 'A';
        c.pgmContext = CardDemoCommarea.PGM_ENTER;
        c.acctId = 12345678901L;
        c.lastMapset = "COADM01";
        c.lastMap = "COADM1A";
        return c;
    }

    /** A 3270 in front of the program: protected MDT fields come back as displayed, typed fields override. */
    static final class Terminal {
        final Cotrtupc program;
        CardDemoCommarea commarea;
        Object state;
        Response last;

        Terminal(Cotrtupc program) {
            this.program = program;
        }

        Response arriveFrom(CardDemoCommarea c) {
            return exchange(new Request(Aid.ENTER, Map.of(), c, null, false));
        }

        Response press(Aid aid, String... typed) {
            Map<String, String> fields = new LinkedHashMap<>();
            if (last != null && last.next() == Next.RETURN_TRANSID) {
                fields.put("TRTYPCD", last.fields().get("TRTYPCD"));
                fields.put("TRTYDSC", last.fields().get("TRTYDSC"));
            }
            for (int i = 0; i < typed.length; i += 2) {
                fields.put(typed[i], typed[i + 1]);
            }
            return exchange(new Request(aid, fields, commarea, state, false));
        }

        Response exchange(Request r) {
            last = program.handle(r);
            commarea = last.commarea();
            state = last.programState();
            return last;
        }

        CotrtupcState st() {
            return (CotrtupcState) state;
        }

        String f(String name) {
            return last.fields().get(name);
        }
    }

    Response showType01() {
        t.arriveFrom(fromAdminMenu());
        return t.press(Aid.ENTER, "TRTYPCD", "1");
    }

    // ------------------------------------------------------------------ entry, header

    @Test
    @DisplayName("BR-COTRTUPC-001 first entry from the Admin Menu wipes the COMMAREA and shows the empty search screen")
    void firstEntryFromAdminMenu() {
        Response r = t.arriveFrom(fromAdminMenu());

        assertThat(r.next()).isEqualTo(Next.RETURN_TRANSID);
        assertThat(r.transid()).isEqualTo("CTTU");
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("", 50));
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYPCD");
        assertThat(r.commarea().fromProgram).isEqualTo("        ");
        assertThat(r.commarea().fromTranid).isEqualTo("    ");
        assertThat(r.commarea().userId).isEqualTo("        ");
        assertThat(r.commarea().userType).isEqualTo(' ');
        assertThat(r.commarea().acctId).isZero();
        assertThat(r.commarea().pgmContext).isEqualTo(CardDemoCommarea.PGM_REENTER);
        assertThat(t.st().changeAction).isEqualTo("\0");
    }

    @Test
    @DisplayName("BR-COTRTUPC-001 EIBCALEN zero (no COMMAREA) starts fresh too")
    void firstEntryWithoutCommarea() {
        Response r = t.exchange(new Request(Aid.ENTER, Map.of(), null, null, true));
        assertThat(r.next()).isEqualTo(Next.RETURN_TRANSID);
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(r.commarea().pgmContext).isEqualTo(CardDemoCommarea.PGM_REENTER);
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 header: titles, CTTU, COTRTUPC, mm/dd/yy, hh:mm:ss and exact field widths")
    void headerAndLineWidths() {
        t.arriveFrom(fromAdminMenu());
        assertThat(t.f("TRNNAME")).isEqualTo("CTTU");
        assertThat(t.f("PGMNAME")).isEqualTo("COTRTUPC");
        assertThat(t.f("TITLE01")).isEqualTo("      AWS Mainframe Modernization       ");
        assertThat(t.f("TITLE02")).isEqualTo("              CardDemo                  ");
        assertThat(t.f("CURDATE")).isEqualTo("12/17/26");
        assertThat(t.f("CURTIME")).isEqualTo("07:13:05");
        assertThat(t.f("INFOMSG")).hasSize(45);
        assertThat(t.f("ERRMSG")).hasSize(78);
        assertThat(t.f("INFOMSGA")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEYS")).isEqualTo("ENTER=Process F3=Exit");
        assertThat(t.f("FKEYSA")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEY06")).isEqualTo("F6=Add");
        assertThat(t.last.fields()).doesNotContainKeys("FKEY04A", "FKEY05A", "FKEY06A", "FKEY12A");
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 information line is centred in 40 (fraction dropped) inside the 45-wide field")
    void infoLineCentring() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        t.press(Aid.PF5);
        assertThat(t.f("INFOMSG")).isEqualTo("     Changes committed to database           ");
        assertThat(t.f("INFOMSG").indexOf('C')).isEqualTo(5);
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 error line shows the 75-character message in the 78-wide field")
    void errorLineWidth() {
        t.arriveFrom(fromAdminMenu());
        db.failNext("select", -999, "x".repeat(70));
        t.press(Aid.ENTER, "TRTYPCD", "07");
        String msg = t.f("ERRMSG");
        assertThat(msg).hasSize(78).endsWith("   ");
        assertThat(msg.substring(0, 75)).isEqualTo(
                "Error accessing: TRANSACTION_TYPE table. SQLCODE: -999: F" + "x".repeat(18));
    }

    // ------------------------------------------------------------------ lookup and code edits

    @Test
    @DisplayName("BR-COTRTUPC-006 a found type is shown with the description open, F4 and F12 offered")
    void lookupFound() {
        Response r = showType01();
        assertThat(db.log).containsExactly("SELECT 01");
        assertThat(t.st().changeAction).isEqualTo("S");
        assertThat(t.f("TRTYPCD")).isEqualTo("01");
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase", 50));
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYDSC");
        assertThat(t.f("FKEY04A")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEY12A")).isEqualTo("DFHBMASB");
        assertThat(r.fields()).doesNotContainKey("FKEY05A");
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 a missing type shows the not-found prompt, red open code and F5/F12")
    void lookupNotFound() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "45");
        assertThat(t.st().changeAction).isEqualTo("X");
        assertThat(t.f("ERRMSG")).isEqualTo(err("No record found for this key in database"));
        assertThat(t.f("INFOMSG")).isEqualTo(NOT_FOUND_INFO);
        assertThat(t.f("TRTYPCD")).isEqualTo("45");
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("TRTYPCDC")).isEqualTo("DFHRED");
        assertThat(t.f("FKEY05A")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEY12A")).isEqualTo("DFHBMASB");
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 code edits: supplied, numeric, not zero; errors blank the code and turn it red")
    void codeEdits() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "  ");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Tran Type code must be supplied."));
        assertThat(t.f("TRTYPCD")).isEqualTo("* ");
        assertThat(t.f("TRTYPCDC")).isEqualTo("DFHRED");
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.st().changeAction).isEqualTo("\0");

        t.press(Aid.ENTER, "TRTYPCD", "*");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Tran Type code must be supplied."));

        t.press(Aid.ENTER, "TRTYPCD", "A1");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Tran Type code must be numeric."));
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
        assertThat(t.f("TRTYPCDC")).isEqualTo("DFHRED");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYPCD");

        for (String zero : new String[] {"0", "00", ".0", "-0"}) {
            t.press(Aid.ENTER, "TRTYPCD", zero);
            assertThat(t.f("ERRMSG")).as(zero).isEqualTo(err("Tran Type code must not be zero."));
        }
        assertThat(db.log).isEmpty();
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 valid codes are normalised to two digits; sign and decimal point are accepted")
    void codeNormalisation() {
        t.arriveFrom(fromAdminMenu());
        String[][] cases = {{"1", "01"}, {" 2", "02"}, {"-3", "03"}, {"3-", "03"}, {"+1", "01"}, {"1.", "01"}, {".5", "00"}};
        for (String[] c : cases) {
            db.log.clear();
            t.press(Aid.ENTER, "TRTYPCD", c[0]);
            assertThat(db.log).as(c[0]).containsExactly("SELECT " + c[1]);
            t.press(Aid.PF3);
            t.arriveFrom(fromAdminMenu());
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 read error message: prefix, ----9 SQLCODE, SQLERRM with its two length bytes, cut at 75")
    void readErrorMessage() {
        t.arriveFrom(fromAdminMenu());
        db.failNext("select", -999, "connection lost");
        t.press(Aid.ENTER, "TRTYPCD", "01");
        assertThat(t.f("ERRMSG")).isEqualTo(
                err("Error accessing: TRANSACTION_TYPE table. SQLCODE: -999: \u000fconnection lost   "));
        assertThat(t.st().changeAction).isEqualTo("X");
    }

    // ------------------------------------------------------------------ change and save

    @Test
    @DisplayName("BR-COTRTUPC-008 valid changes lock the screen and ask for F5; Enter keeps the state; F5 saves as validated")
    void twoStepSave() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "  Purchase Online  ");
        assertThat(t.st().changeAction).isEqualTo("N");
        assertThat(t.f("INFOMSG")).isEqualTo(CONFIRM_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase Online", 50));
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("FKEY05A")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEY12A")).isEqualTo("DFHBMASB");
        assertThat(t.last.fields()).doesNotContainKey("FKEY04A");
        assertThat(db.syncpoints).isZero();

        t.press(Aid.ENTER);
        assertThat(t.st().changeAction).isEqualTo("N");
        assertThat(t.f("INFOMSG")).isEqualTo(CONFIRM_INFO);

        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("C");
        assertThat(t.f("INFOMSG")).isEqualTo(COMMITTED_INFO);
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase Online", 50));
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(db.rows.get("01")).isEqualTo(pad("Purchase Online", 50));
        assertThat(db.log).containsSubsequence("UPDATE 01 " + pad("Purchase Online", 50), "SYNCPOINT");
        assertThat(db.syncpoints).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTUPC-008 a failed description edit stays in edit mode and F12 is refused there")
    void editFailureStaysInEditMode() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchase-Online");
        assertThat(t.st().changeAction).isEqualTo("E");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Transaction Desc can have numbers or alphabets only."));
        assertThat(t.f("INFOMSG")).isEqualTo(CHANGES_INFO);
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("TRTYDSCC")).isEqualTo("DFHRED");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYDSC");

        t.press(Aid.PF12);
        assertThat(t.st().changeAction).isEqualTo("E");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Invalid key pressed"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-005 blank description is redisplayed as a red asterisk")
    void blankDescription() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "*");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Transaction Desc must be supplied."));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("*", 50));
        assertThat(t.f("TRTYDSCC")).isEqualTo("DFHRED");
    }

    @Test
    @DisplayName("BR-COTRTUPC-007 a case-only or padding-only change is 'no change' and cannot be saved")
    void caseOnlyChangeIsNoChange() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "  PURCHASE");
        assertThat(t.st().changeAction).isEqualTo("S");
        assertThat(t.f("ERRMSG")).isEqualTo(err("No change detected with respect to values fetched."));
        assertThat(t.f("CURSOR")).isEqualTo("TRTYDSC");
        assertThat(t.f("FKEY05A")).isNull();
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 BR-COTRTUPC-013 F5 after not-found adds the type; description stored padded to 50")
    void addNewType() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "7");
        assertThat(t.st().changeAction).isEqualTo("X");

        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("R");
        assertThat(t.f("INFOMSG")).isEqualTo(NEWDATA_INFO);
        assertThat(t.f("TRTYPCD")).isEqualTo("07");
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYDSC");
        assertThat(t.f("FKEY12A")).isEqualTo("DFHBMASB");

        t.press(Aid.ENTER, "TRTYDSC", "Refund");
        assertThat(t.st().changeAction).isEqualTo("N");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("C");
        assertThat(db.log).containsSubsequence("UPDATE 07 " + pad("Refund", 50), "INSERT 07 " + pad("Refund", 50),
                "SYNCPOINT");
        assertThat(db.rows.get("07")).isEqualTo(pad("Refund", 50)).hasSize(50);
    }

    @Test
    @DisplayName("BR-COTRTUPC-010 a -911 on update shows the lock message and 'Changes unsuccessful'")
    void lockError() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        db.failNext("update", -911, "deadlock detected");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("L");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Could not lock record for update"));
        assertThat(t.f("INFOMSG")).isEqualTo(FAILURE_INFO);
        assertThat(db.syncpoints).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-011 a failed update shows the Db2 error but the screen says the changes were committed")
    void failedUpdateShownAsCommitted() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        db.failNext("update", -999, "boom");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("C");
        assertThat(t.f("INFOMSG")).isEqualTo(COMMITTED_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(
                err("Error updating: TRANSACTION_TYPE Table. SQLCODE: -999: \u0004boom" + " ".repeat(15)));
        assertThat(db.syncpoints).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-012 an insert error shows the UPDATE's '  100' and only 8 bytes of SQLERRM")
    void insertErrorShowsStaleSqlcode() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "08");
        t.press(Aid.PF5);
        t.press(Aid.ENTER, "TRTYDSC", "Fee");
        db.failNext("insert", -803, InMemoryCotrtupcTransactionTypeRepository.DUPLICATE_MESSAGE);
        t.press(Aid.PF5);
        char len = (char) InMemoryCotrtupcTransactionTypeRepository.DUPLICATE_MESSAGE.length();
        assertThat(t.f("ERRMSG")).isEqualTo(
                err("Error inserting record into: TRANSACTION_TYPE Table. SQLCODE:  100: " + len + "duplic"));
        assertThat(t.st().changeAction).isEqualTo("C");
        assertThat(t.f("INFOMSG")).isEqualTo(COMMITTED_INFO);
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 a different code on the not-found screen is looked up as typed (1150 stores it before 1200 compares)")
    void differentCodeOnNotFoundScreen() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "45");
        db.log.clear();
        t.press(Aid.ENTER, "TRTYPCD", "02");
        assertThat(db.log).containsExactly("SELECT 02");
        assertThat(t.st().changeAction).isEqualTo("S");
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Payment", 50));
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 codes typed on the not-found screen skip the code edits, so '5' and 'A1' are read and inserted unnormalised")
    void notFoundScreenSkipsCodeEdits() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "45");
        db.log.clear();
        t.press(Aid.ENTER, "TRTYPCD", "5");
        assertThat(db.log).containsExactly("SELECT 5 ");
        assertThat(t.f("TRTYPCD")).isEqualTo("5 ");
        assertThat(t.f("ERRMSG")).isEqualTo(err("No record found for this key in database"));

        t.press(Aid.ENTER, "TRTYPCD", "A1");
        assertThat(db.log).endsWith("SELECT A1");
        assertThat(t.st().changeAction).isEqualTo("X");
        t.press(Aid.PF5);
        t.press(Aid.ENTER, "TRTYDSC", "Bad code");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("C");
        assertThat(db.rows.get("A1")).isEqualTo(pad("Bad code", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 the same code on the not-found screen repeats the lookup; a blank one fails the code edit")
    void sameCodeOnNotFoundScreen() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "45");
        db.log.clear();
        t.press(Aid.ENTER);
        assertThat(db.log).containsExactly("SELECT 45");
        assertThat(t.st().changeAction).isEqualTo("X");
        assertThat(t.f("ERRMSG")).isEqualTo(err("No record found for this key in database"));

        t.press(Aid.ENTER, "TRTYPCD", "*");
        assertThat(db.log).hasSize(1);
        assertThat(t.f("ERRMSG")).isEqualTo(err("Tran Type code must be supplied."));
        assertThat(t.st().changeAction).isEqualTo("\0");
    }

    // ------------------------------------------------------------------ delete

    @Test
    @DisplayName("BR-COTRTUPC-015 F4 asks for delete confirmation, hides the Enter legend and refuses Enter")
    void deleteConfirmation() {
        showType01();
        t.press(Aid.PF4);
        assertThat(t.st().changeAction).isEqualTo("9");
        assertThat(t.f("INFOMSG")).isEqualTo(DELETE_CONFIRM_INFO);
        assertThat(t.f("FKEYSA")).isEqualTo("DFHBMDAR");
        assertThat(t.f("FKEY04A")).isEqualTo("DFHBMASB");
        assertThat(t.f("FKEY12A")).isEqualTo("DFHBMASB");
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMPRF");

        t.press(Aid.ENTER);
        assertThat(t.st().changeAction).isEqualTo("9");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Invalid key pressed"));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-016 second F4 deletes the fetched code, commits and shows 'Delete successful.'")
    void deleteSucceeds() {
        showType01();
        t.press(Aid.PF4);
        t.press(Aid.PF4, "TRTYPCD", "03");
        assertThat(db.log).contains("DELETE 01");
        assertThat(db.rows).doesNotContainKey("01").containsKey("03");
        assertThat(db.syncpoints).isEqualTo(1);
        assertThat(t.st().changeAction).isEqualTo("7");
        assertThat(t.f("INFOMSG")).isEqualTo(DELETED_INFO);
        assertThat(t.f("TRTYPCD")).isEqualTo("01");
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase", 50));
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-016 other delete failures show 'Delete failed with message:...', red code, 'Changes unsuccessful'")
    void deleteFails() {
        showType01();
        t.press(Aid.PF4);
        db.rows.remove("01");
        t.press(Aid.PF4);
        assertThat(t.st().changeAction).isEqualTo("6");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Delete failed with message:SQLCODE :  100:" + " ".repeat(33)));
        assertThat(t.f("TRTYPCD")).isEqualTo("01");
        assertThat(t.f("TRTYPCDC")).isEqualTo("DFHRED");
        assertThat(t.f("INFOMSG")).isEqualTo(FAILURE_INFO);
        assertThat(db.syncpoints).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-017 -532 appends SQLERRM twice, leaves state 8, and the next Enter abends 9999")
    void deleteBlockedByChildRows() {
        db.childOf("01");
        showType01();
        t.press(Aid.PF4);
        t.press(Aid.PF4);
        assertThat(t.st().changeAction).isEqualTo("8");
        String fk = InMemoryCotrtupcTransactionTypeRepository.FK_MESSAGE;
        assertThat(t.f("ERRMSG")).isEqualTo(
                err("Please delete associated child records first:SQLCODE : -532: " + (char) 70 + fk.substring(0, 13)));
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMPRF");
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMPRF");
        assertThat(t.last.fields()).doesNotContainKeys("FKEY04A", "FKEY05A", "FKEY12A");
        assertThat(db.rows).containsKey("01");

        Response r = t.press(Aid.ENTER);
        assertThat(r.next()).isEqualTo(Next.ABEND);
        assertThat(r.abendCode()).isEqualTo("9999");
    }

    // ------------------------------------------------------------------ cancel, restart, keys, exit

    @Test
    @DisplayName("BR-COTRTUPC-018 F12 on the delete confirmation cancels to the search screen with the code cleared")
    void cancelDelete() {
        showType01();
        t.press(Aid.PF4);
        db.log.clear();
        t.press(Aid.PF12);
        assertThat(db.log).isEmpty();
        assertThat(t.st().changeAction).isEqualTo("\0");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Delete was cancelled"));
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMFSE");
    }

    @Test
    @DisplayName("BR-COTRTUPC-018 F12 on validated changes restores the fetched values without re-reading")
    void cancelUpdate() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        db.log.clear();
        t.press(Aid.PF12);
        assertThat(db.log).isEmpty();
        assertThat(t.st().changeAction).isEqualTo("B");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Update was cancelled"));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase", 50));
        assertThat(t.f("INFOMSG")).isEqualTo(CHANGES_INFO);
        assertThat(t.f("TRTYDSCA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYDSC");
    }

    @Test
    @DisplayName("BR-COTRTUPC-018 F12 on a shown type returns to the empty search screen")
    void cancelShown() {
        showType01();
        t.press(Aid.PF12);
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-019 after a save, a delete or a failed save the next key shows the empty search screen")
    void restartAfterOutcome() {
        showType01();
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("C");
        t.press(Aid.ENTER, "TRTYPCD", "02");
        assertThat(db.log).doesNotContain("SELECT 02");
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(t.st().changeAction).isEqualTo("\0");

        t.press(Aid.ENTER, "TRTYPCD", "02");
        t.press(Aid.PF4);
        t.press(Aid.PF4);
        assertThat(t.st().changeAction).isEqualTo("7");
        t.press(Aid.PF4);
        assertThat(t.f("ERRMSG")).isEqualTo(err(""));
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.st().changeAction).isEqualTo("\0");

        t.press(Aid.ENTER, "TRTYPCD", "03");
        t.press(Aid.ENTER, "TRTYDSC", "Credits");
        db.failNext("update", -911, "");
        t.press(Aid.PF5);
        assertThat(t.st().changeAction).isEqualTo("L");
        t.press(Aid.ENTER);
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.st().changeAction).isEqualTo("\0");
    }

    @Test
    @DisplayName("BR-COTRTUPC-019 a cancelled new-type entry restarts on the next key")
    void restartAfterCancelledNewType() {
        t.arriveFrom(fromAdminMenu());
        t.press(Aid.ENTER, "TRTYPCD", "09");
        t.press(Aid.PF5);
        t.press(Aid.ENTER, "TRTYDSC", "Interest");
        t.press(Aid.PF12);
        assertThat(t.st().changeAction).isEqualTo("B");
        assertThat(t.f("INFOMSG")).isEqualTo(SEARCH_INFO);
        assertThat(t.f("TRTYPCDA")).isEqualTo("DFHBMFSE");
        assertThat(t.f("CURSOR")).isEqualTo("TRTYPCD");
        t.press(Aid.ENTER, "TRTYPCD", "01");
        assertThat(t.st().changeAction).isEqualTo("\0");
        assertThat(t.f("TRTYPCD")).isEqualTo("  ");
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 an invalid key redisplays the current state without reading input")
    void invalidKey() {
        showType01();
        t.press(Aid.PF6, "TRTYDSC", "Changed");
        assertThat(t.st().changeAction).isEqualTo("S");
        assertThat(t.f("ERRMSG")).isEqualTo(err("Invalid key pressed"));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchase", 50));
        t.press(null);
        assertThat(t.f("ERRMSG")).isEqualTo(err("Invalid key pressed"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 PF13-PF24 map to PF1-PF12")
    void pfKeyRemap() {
        assertThat(Cotrtupc.eibaid("PF15")).isEqualTo(Aid.PF3);
        assertThat(Cotrtupc.eibaid("PF24")).isEqualTo(Aid.PF12);
        assertThat(Cotrtupc.eibaid("pf5")).isEqualTo(Aid.PF5);
        assertThat(Cotrtupc.eibaid("ENTER")).isEqualTo(Aid.ENTER);
        assertThat(Cotrtupc.eibaid("PF25")).isNull();
        assertThat(Cotrtupc.eibaid("PEN")).isNull();
    }

    @Test
    @DisplayName("BR-COTRTUPC-021 F5 on the delete confirmation abends 9999 with the raw ABEND-DATA")
    void f5OnDeleteConfirmationAbends() {
        showType01();
        t.press(Aid.PF4);
        Response r = t.press(Aid.PF5);
        assertThat(r.next()).isEqualTo(Next.ABEND);
        assertThat(r.abendCode()).isEqualTo("9999");
        assertThat(r.plainText()).isEqualTo("9999COTRTUPC" + " ".repeat(50) + pad("UNEXPECTED DATA SCENARIO", 72))
                .hasSize(134);
        assertThat(db.rows).containsKey("01");
    }

    @Test
    @DisplayName("BR-COTRTUPC-003 F3 syncpoints and XCTLs to the Admin Menu with the COMMAREA set as legacy")
    void exitWithF3() {
        showType01();
        Response r = t.press(Aid.PF3);
        assertThat(r.next()).isEqualTo(Next.XCTL);
        assertThat(r.program()).isEqualTo("COADM01C");
        CardDemoCommarea c = r.commarea();
        assertThat(c.toTranid).isEqualTo("CA00");
        assertThat(c.toProgram).isEqualTo("COADM01C");
        assertThat(c.fromTranid).isEqualTo("CTTU");
        assertThat(c.fromProgram).isEqualTo("COTRTUPC");
        assertThat(c.userType).isEqualTo('A');
        assertThat(c.pgmContext).isEqualTo(CardDemoCommarea.PGM_ENTER);
        assertThat(c.lastMapset).isEqualTo("COTRTUP");
        assertThat(c.lastMap).isEqualTo("CTRTUPA");
        assertThat(c.userId).isEqualTo("        ");
        assertThat(r.programState()).isNull();
        assertThat(db.syncpoints).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTUPC-003 F3 returns to the caller recorded in a re-entered COMMAREA")
    void exitToRecordedCaller() {
        CardDemoCommarea c = fromAdminMenu();
        c.fromTranid = "CTLI";
        c.fromProgram = "COTRTLIC";
        c.pgmContext = CardDemoCommarea.PGM_REENTER;
        Response r = t.exchange(new Request(Aid.PF3, Map.of(), c, new CotrtupcState(), false));
        assertThat(r.program()).isEqualTo("COTRTLIC");
        assertThat(r.commarea().toTranid).isEqualTo("CTLI");
    }

    @Test
    @DisplayName("BR-COTRTUPC-024 values shown: fetched values on shown/delete screens, entered values in edit states")
    void valuesPerState() {
        showType01();
        assertThat(t.st().newType).isEqualTo("  ");
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        assertThat(t.st().newDesc).isEqualTo(pad("Purchases", 50));
        assertThat(t.st().oldDesc).isEqualTo(pad("Purchase", 50));
        assertThat(t.f("TRTYDSC")).isEqualTo(pad("Purchases", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-023 F6=Add is never enabled")
    void f6NeverShown() {
        showType01();
        assertThat(t.last.fields()).doesNotContainKey("FKEY06A");
        t.press(Aid.ENTER, "TRTYDSC", "Purchases");
        assertThat(t.last.fields()).doesNotContainKey("FKEY06A");
    }
}
