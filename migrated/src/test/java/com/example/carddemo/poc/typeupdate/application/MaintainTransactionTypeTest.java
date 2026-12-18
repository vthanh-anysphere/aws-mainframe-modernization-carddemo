package com.example.carddemo.poc.typeupdate.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.typeupdate.adapter.memory.InMemoryTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.adapter.web.CommareaCodec;
import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.Alphanumeric;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Attribute;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Color;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Cursor;
import com.example.carddemo.poc.typeupdate.domain.SqlResult;
import com.example.carddemo.shared.domain.TransactionType;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Characterisation of COTRTUPC task by task. Codes and descriptions come from the Db2 load of
 * app/app-transaction-type-db2/ctl/DB2LTTYP.ctl:17-23 (every seeded code has category rows, DB2LTCAT.ctl:20-37);
 * texts are the program's literals at the cited lines.
 */
class MaintainTransactionTypeTest {

    // COTRTUPC.cbl:147-148
    private static final String SEARCH_PROMPT = "Enter transaction type to be maintained";
    private static final String NONE = " ";

    private static String info(int leading, String text) {
        return Alphanumeric.move(" ".repeat(leading) + text, 45);
    }

    private static String error(String text) {
        return Alphanumeric.move(text, 78);
    }

    private static String desc(String text) {
        return Alphanumeric.move(text, 50);
    }

    private static Terminal atSearchScreen(Terminal t) {
        t.press(AidKey.DFHENTER, NONE, NONE);
        return t;
    }

    private static Terminal showing(Terminal t, String code) {
        atSearchScreen(t).press(AidKey.DFHENTER, code, NONE);
        return t;
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 BR-COTRTUPC-008 BR-COTRTUPC-043 no COMMAREA: empty search screen, header, re-entry set")
    void firstStart() {
        Terminal t = new Terminal();
        t.press(AidKey.DFHENTER, NONE, NONE);
        // app/cpy/COTTL01Y.cpy:18-22; COTRTUPC.cbl:201-204
        assertThat(t.screen().title01()).isEqualTo("      AWS Mainframe Modernization       ");
        assertThat(t.screen().title02()).isEqualTo("              CardDemo                  ");
        assertThat(t.screen().trnname()).isEqualTo("CTTU");
        assertThat(t.screen().pgmname()).isEqualTo("COTRTUPC");
        assertThat(t.screen().curdate()).isEqualTo("12/18/26");
        assertThat(t.screen().curtime()).isEqualTo("09:05:07");
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
        assertThat(t.screen().infomsg().attribute()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.error()).isEqualTo(error(""));
        assertThat(t.screen().trtypcd().value()).isEqualTo(Alphanumeric.lowValues(2));
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYPCD);
        assertThat(t.action()).isEqualTo('\0');
        assertThat(t.area().isPgmReenter()).isTrue();
        assertThat(t.commarea()).hasSize(2000);
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 BR-COTRTUPC-008 a COMMAREA from the admin menu is restored; the account id is cleared")
    void startedFromAdminMenu() {
        // COTRTUPC.cbl:209-212 (COADM01C / CA00); acct id app/data/ASCII/acctdata.txt:1, card app/data/ASCII/carddata.txt:1
        byte[] fromMenu = CommareaCodec.cardDemoLayout().blank()
                .withText("CDEMO-FROM-PROGRAM", "COADM01C").withText("CDEMO-FROM-TRANID", "CA00")
                .withNumber("CDEMO-ACCT-ID", new BigDecimal("00000000001"))
                .withNumber("CDEMO-CARD-NUM", new BigDecimal("0500024453765740")).toBytes();
        Terminal t = new Terminal().startedWith(fromMenu);
        t.press(AidKey.DFHENTER, NONE, NONE);
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
        assertThat(t.area().number("CDEMO-ACCT-ID")).isZero();
        assertThat(t.area().number("CDEMO-CARD-NUM")).isEqualByComparingTo("500024453765740");
        assertThat(t.area().fromProgram()).isEqualTo("COADM01C");
        assertThat(t.area().isPgmReenter()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTUPC-003 the conversation state travels in the 2000-byte COMMAREA after the CardDemo area")
    void stateInCommarea() {
        Terminal t = showing(new Terminal(), "1");
        byte[] area = t.commarea();
        // COTRTUPC.cbl:296-335: action, old type, old description, new type, new description
        assertThat((char) area[160]).isEqualTo('S');
        assertThat(new String(area, 161, 2, StandardCharsets.ISO_8859_1)).isEqualTo("01");
        assertThat(new String(area, 163, 50, StandardCharsets.ISO_8859_1)).isEqualTo(desc("PURCHASE"));
        assertThat(new String(area, 265, 1735, StandardCharsets.ISO_8859_1)).isBlank();
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 BR-COTRTUPC-007 F3 (and F15) transfer to the admin menu when no caller is recorded")
    void exitToAdminMenu() {
        Terminal t = atSearchScreen(new Terminal());
        ScreenReply reply = t.press(AidKey.DFHPF15);
        assertThat(reply).isInstanceOf(ScreenReply.Transferred.class);
        LegacyHandOff handOff = ((ScreenReply.Transferred) reply).handOff();
        // COTRTUPC.cbl:209-212, 431-451; app/cpy/COCOM01Y.cpy:27
        assertThat(handOff.program()).isEqualTo("COADM01C");
        assertThat(handOff.commarea().text("CDEMO-TO-TRANID")).isEqualTo("CA00");
        assertThat(handOff.commarea().text("CDEMO-FROM-TRANID")).isEqualTo("CTTU");
        assertThat(handOff.commarea().text("CDEMO-FROM-PROGRAM")).isEqualTo("COTRTUPC");
        assertThat(handOff.commarea().text("CDEMO-USER-TYPE")).isEqualTo("A");
        assertThat(handOff.commarea().isPgmEnter()).isTrue();
        assertThat(handOff.commarea().text("CDEMO-LAST-MAPSET")).isEqualTo("COTRTUP");
        assertThat(handOff.commarea().text("CDEMO-LAST-MAP")).isEqualTo("CTRTUPA");
        assertThat(((InMemoryTransactionTypeTable) t.table).syncpoints()).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTUPC-007 F3 goes back to the recorded caller, the transaction type list")
    void exitToCaller() {
        // COTRTUPC.cbl:217-220 (COTRTLIC / CTLI)
        byte[] fromList = CommareaCodec.cardDemoLayout().blank()
                .withText("CDEMO-FROM-PROGRAM", "COTRTLIC").withText("CDEMO-FROM-TRANID", "CTLI").toBytes();
        Terminal t = new Terminal().startedWith(fromList);
        t.press(AidKey.DFHENTER, NONE, NONE);
        LegacyHandOff handOff = ((ScreenReply.Transferred) t.press(AidKey.DFHPF3)).handOff();
        assertThat(handOff.program()).isEqualTo("COTRTLIC");
        assertThat(handOff.commarea().text("CDEMO-TO-TRANID")).isEqualTo("CTLI");
    }

    @Test
    @DisplayName("BR-COTRTUPC-005 keys not accepted in the state show 'Invalid key pressed' and change nothing")
    void invalidKeys() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF6);
        // COTRTUPC.cbl:193-194
        assertThat(t.error()).isEqualTo(error("Invalid key pressed"));
        assertThat(t.action()).isEqualTo('S');
        t.press(AidKey.DFHPF4);
        t.press(AidKey.DFHENTER);
        assertThat(t.error()).isEqualTo(error("Invalid key pressed"));
        assertThat(t.action()).isEqualTo('9');
        t.press(AidKey.DFHCLEAR);
        assertThat(t.action()).isEqualTo('9');
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 BR-COTRTUPC-034 F12 on shown details restarts at the empty search screen")
    void cancelShownDetails() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF12);
        assertThat(t.action()).isEqualTo('\0');
        assertThat(t.screen().trtypcd().value()).isEqualTo(Alphanumeric.lowValues(2));
        assertThat(t.error()).isEqualTo(error(""));
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
    }

    @Test
    @DisplayName("BR-COTRTUPC-015 BR-COTRTUPC-016 BR-COTRTUPC-013 a valid code is normalised and its row shown")
    void lookUp() {
        Terminal t = showing(new Terminal(), "1");
        // DB2LTTYP.ctl:17
        assertThat(t.screen().trtypcd().value()).isEqualTo("01");
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("PURCHASE"));
        assertThat(t.action()).isEqualTo('S');
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYDSC);
        assertThat(t.screen().fkey04()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.screen().fkey05()).isEqualTo(Attribute.MAP_DEFAULT);
        assertThat(t.screen().fkey12()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.state().oldDetails().type()).isEqualTo("01");
        assertThat(t.state().newDetails().type()).isEqualTo("  ");
    }

    @Test
    @DisplayName("BR-COTRTUPC-013 sign and fraction are dropped: '-1' looks up 01, '.5' looks up 00")
    void normalisationQuirks() {
        Terminal t = showing(new Terminal(), "-1");
        assertThat(t.screen().trtypcd().value()).isEqualTo("01");
        t = showing(new Terminal(), ".5");
        assertThat(t.action()).isEqualTo('X');
        assertThat(t.screen().trtypcd().value()).isEqualTo("00");
        t = showing(new Terminal(), " 5");
        // DB2LTTYP.ctl:21
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("REFUND"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 BR-COTRTUPC-010 BR-COTRTUPC-014 an empty or '*' code: must be supplied, '*' in red")
    void codeRequired() {
        for (String empty : new String[] {"  ", "*"}) {
            Terminal t = atSearchScreen(new Terminal());
            t.press(AidKey.DFHENTER, empty, NONE);
            // COTRTUPC.cbl:826, 921-927
            assertThat(t.error()).isEqualTo(error("Tran Type code must be supplied."));
            assertThat(t.screen().trtypcd().value()).isEqualTo("* ");
            assertThat(t.screen().trtypcd().color()).isEqualTo(Color.DFHRED);
            assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYPCD);
            assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
            assertThat(t.action()).isEqualTo('\0');
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-011 BR-COTRTUPC-014 a non-numeric code is rejected, shown empty in red")
    void codeNumeric() {
        Terminal t = atSearchScreen(new Terminal());
        t.press(AidKey.DFHENTER, "A1", NONE);
        // COTRTUPC.cbl:941-946
        assertThat(t.error()).isEqualTo(error("Tran Type code must be numeric."));
        assertThat(t.screen().trtypcd().value()).isEqualTo(Alphanumeric.lowValues(2));
        assertThat(t.screen().trtypcd().color()).isEqualTo(Color.DFHRED);
        assertThat(t.action()).isEqualTo('\0');
    }

    @Test
    @DisplayName("BR-COTRTUPC-012 a zero code is rejected")
    void codeNotZero() {
        for (String zero : new String[] {"0", "00"}) {
            Terminal t = atSearchScreen(new Terminal());
            t.press(AidKey.DFHENTER, zero, NONE);
            // COTRTUPC.cbl:959-964
            assertThat(t.error()).isEqualTo(error("Tran Type code must not be zero."));
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-017 an unknown code: not found, red, editable, F5 to add")
    void notFound() {
        Terminal t = showing(new Terminal(), "99");
        // COTRTUPC.cbl:175-176, 149-150
        assertThat(t.error()).isEqualTo(error("No record found for this key in database"));
        assertThat(t.action()).isEqualTo('X');
        assertThat(t.screen().trtypcd().value()).isEqualTo("99");
        assertThat(t.screen().trtypcd().color()).isEqualTo(Color.DFHRED);
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.info()).isEqualTo(info(4, "Press F05 to add. F12 to cancel"));
        assertThat(t.screen().fkey05()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.screen().fkey12()).isEqualTo(Attribute.DFHBMASB);
    }

    @Test
    @DisplayName("BR-COTRTUPC-018 Enter with the same code on the not-found screen looks it up again")
    void repeatLookUp() {
        Terminal t = showing(new Terminal(), "99");
        ((InMemoryTransactionTypeTable) t.table).executeInsert(new TransactionType("99", "LATE FEE"));
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('S');
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("LATE FEE"));
    }

    /**
     * The catalog statement says a different code is not looked up. The code does look it up: 1150 moves the typed
     * code into TTUP-NEW-TTYP-TYPE (COTRTUPC.cbl:671-672) before 1200 compares the typed code with that same field
     * (lines 698-707), so the test is always true and the raw, unedited code is read (open question in
     * MIGRATION_NOTES.md).
     */
    @Test
    @DisplayName("BR-COTRTUPC-019 a different code on the not-found screen is looked up as typed, without the code edits")
    void differentCodeOnNotFound() {
        Terminal t = showing(new Terminal(), "99");
        t.press(AidKey.DFHENTER, "02", NONE);
        // DB2LTTYP.ctl:18
        assertThat(t.action()).isEqualTo('S');
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("PAYMENT"));
        t = showing(new Terminal(), "99");
        t.press(AidKey.DFHENTER, "2", NONE);
        assertThat(t.action()).isEqualTo('X');
        assertThat(t.screen().trtypcd().value()).isEqualTo("2 ");
        t.press(AidKey.DFHENTER, "AB", NONE);
        assertThat(t.action()).isEqualTo('X');
        assertThat(t.screen().trtypcd().value()).isEqualTo("AB");
        assertThat(t.error()).isEqualTo(error("No record found for this key in database"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 BR-COTRTUPC-024 an emptied description: must be supplied, '*' in red, editable")
    void descriptionRequired() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHENTER, "01", "*");
        // COTRTUPC.cbl:758, 864-869
        assertThat(t.error()).isEqualTo(error("Transaction Desc must be supplied."));
        assertThat(t.action()).isEqualTo('E');
        assertThat(t.screen().trtypcd().value()).isEqualTo("01");
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("*"));
        assertThat(t.screen().trtydsc().color()).isEqualTo(Color.DFHRED);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYDSC);
        // COTRTUPC.cbl:155-156
        assertThat(t.info()).isEqualTo(info(1, "Update transaction type details shown."));
    }

    @Test
    @DisplayName("BR-COTRTUPC-021 change detection ignores case and surrounding spaces")
    void noChangeDetected() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHENTER, "01", "  purchase");
        // COTRTUPC.cbl:179-180
        assertThat(t.error()).isEqualTo(error("No change detected with respect to values fetched."));
        assertThat(t.action()).isEqualTo('S');
        assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYDSC);
    }

    @Test
    @DisplayName("BR-COTRTUPC-023 BR-COTRTUPC-024 a description with punctuation is rejected and shown in red")
    void descriptionCharacters() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHENTER, "01", "PURCHASE-1");
        // COTRTUPC.cbl:891-896
        assertThat(t.error()).isEqualTo(error("Transaction Desc can have numbers or alphabets only."));
        assertThat(t.action()).isEqualTo('E');
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("PURCHASE-1"));
        assertThat(t.screen().trtydsc().color()).isEqualTo(Color.DFHRED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-025 BR-COTRTUPC-027 BR-COTRTUPC-028 validated changes wait for F5, then update and commit")
    void updateDescription() {
        Terminal t = showing(new Terminal(), "03");
        t.press(AidKey.DFHENTER, "03", " STORE CREDIT ");
        assertThat(t.action()).isEqualTo('N');
        // COTRTUPC.cbl:160-161
        assertThat(t.info()).isEqualTo(info(3, "Changes validated.Press F5 to save"));
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().fkey05()).isEqualTo(Attribute.DFHBMASB);
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('N');
        t.press(AidKey.DFHPF5);
        assertThat(t.action()).isEqualTo('C');
        // COTRTUPC.cbl:162-163
        assertThat(t.info()).isEqualTo(info(5, "Changes committed to database"));
        InMemoryTransactionTypeTable rows = (InMemoryTransactionTypeTable) t.table;
        assertThat(rows.find("03").orElseThrow().description()).isEqualTo(desc("STORE CREDIT")).hasSize(50);
        assertThat(rows.syncpoints()).isEqualTo(1);
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
    }

    @Test
    @DisplayName("BR-COTRTUPC-026 BR-COTRTUPC-029 F5 on not found adds a new type: update finds no row, insert")
    void addNewType() {
        Terminal t = showing(new Terminal(), "8");
        t.press(AidKey.DFHPF5);
        assertThat(t.action()).isEqualTo('R');
        // COTRTUPC.cbl:157-158
        assertThat(t.info()).isEqualTo(info(2, "Enter new transaction type details."));
        assertThat(t.screen().trtypcd().value()).isEqualTo("08");
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.screen().cursor()).isEqualTo(Cursor.TRTYDSC);
        t.press(AidKey.DFHENTER, "08", "LATE FEE");
        assertThat(t.action()).isEqualTo('N');
        t.press(AidKey.DFHPF5);
        assertThat(t.action()).isEqualTo('C');
        InMemoryTransactionTypeTable rows = (InMemoryTransactionTypeTable) t.table;
        assertThat(rows.find("08")).contains(new TransactionType("08", desc("LATE FEE")));
        assertThat(rows.size()).isEqualTo(8);
    }

    @Test
    @DisplayName("BR-COTRTUPC-030 BR-COTRTUPC-032 a failed insert shows the update's SQLCODE and still reports committed")
    void insertFails() {
        ScriptedTable table = new ScriptedTable();
        Terminal t = showing(new Terminal(table), "8");
        t.press(AidKey.DFHPF5);
        t.press(AidKey.DFHENTER, "08", "LATE FEE");
        // SQLCODE -911 is tested at COTRTUPC.cbl:1561; here the insert meets it
        table.failInsert(SqlResult.of(SqlResult.LOCK_FAILURE, ""));
        t.press(AidKey.DFHPF5);
        // COTRTUPC.cbl:1610-1614: the displayed code is the update's +100
        assertThat(t.error()).isEqualTo(error("Error inserting record into: TRANSACTION_TYPE Table. SQLCODE:  100:\0\0      "));
        assertThat(t.action()).isEqualTo('C');
        assertThat(t.info()).isEqualTo(info(5, "Changes committed to database"));
        assertThat(table.rows.find("08")).isEmpty();
        assertThat(table.rows.syncpoints()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-031 an update that meets -911 reports the lock and restarts on the next key")
    void updateLocked() {
        ScriptedTable table = new ScriptedTable();
        Terminal t = showing(new Terminal(table), "03");
        t.press(AidKey.DFHENTER, "03", "STORE CREDIT");
        table.failUpdate(SqlResult.of(SqlResult.LOCK_FAILURE, ""));
        t.press(AidKey.DFHPF5);
        // COTRTUPC.cbl:181-182, 164-165
        assertThat(t.error()).isEqualTo(error("Could not lock record for update"));
        assertThat(t.action()).isEqualTo('L');
        assertThat(t.info()).isEqualTo(info(10, "Changes unsuccessful"));
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("STORE CREDIT"));
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');
    }

    @Test
    @DisplayName("BR-COTRTUPC-032 another update failure overwrites the failure flag text, so the state is 'saved'")
    void updateFails() {
        ScriptedTable table = new ScriptedTable();
        Terminal t = showing(new Terminal(table), "03");
        t.press(AidKey.DFHENTER, "03", "STORE CREDIT");
        // SQLCODE -532 is cited at COTRTUPC.cbl:1638; "TOKEN" is placeholder SQLERRMC text
        table.failUpdate(SqlResult.of(SqlResult.DELETE_RESTRICTED, "TOKEN"));
        t.press(AidKey.DFHPF5);
        assertThat(t.error()).isEqualTo(error("Error updating: TRANSACTION_TYPE Table. SQLCODE: -532:\0\u0005TOKEN              "));
        assertThat(t.action()).isEqualTo('C');
        assertThat(t.info()).isEqualTo(info(5, "Changes committed to database"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-033 the save does not check whether the row changed since it was shown")
    void lastSaveWins() {
        Terminal t = showing(new Terminal(), "01");
        ((InMemoryTransactionTypeTable) t.table).executeUpdate(new TransactionType("01", "CHANGED ELSEWHERE"));
        t.press(AidKey.DFHENTER, "01", "PURCHASES");
        t.press(AidKey.DFHPF5);
        assertThat(t.action()).isEqualTo('C');
        assertThat(t.error()).isEqualTo(error(""));
        assertThat(((InMemoryTransactionTypeTable) t.table).find("01").orElseThrow().description()).isEqualTo(desc("PURCHASES"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-034 F12 on validated changes cancels them; the next Enter re-edits")
    void cancelUpdate() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHENTER, "01", "PURCHASES");
        t.press(AidKey.DFHPF12);
        // COTRTUPC.cbl:185-186
        assertThat(t.error()).isEqualTo(error("Update was cancelled"));
        assertThat(t.action()).isEqualTo('B');
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("PURCHASE"));
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(t.info()).isEqualTo(info(1, "Update transaction type details shown."));
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('E');
        assertThat(t.error()).isEqualTo(error("No change detected with respect to values fetched."));
    }

    @Test
    @DisplayName("BR-COTRTUPC-034 F12 on a new record or on delete confirmation goes back to search")
    void cancelNewRecordAndDelete() {
        Terminal t = showing(new Terminal(), "8");
        t.press(AidKey.DFHPF5);
        t.press(AidKey.DFHENTER, "08", "LATE FEE");
        t.press(AidKey.DFHPF12);
        assertThat(t.action()).isEqualTo('B');
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMFSE);
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');

        t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF4);
        t.press(AidKey.DFHPF12);
        // COTRTUPC.cbl:191-192
        assertThat(t.error()).isEqualTo(error("Delete was cancelled"));
        assertThat(t.action()).isEqualTo('\0');
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
    }

    @Test
    @DisplayName("BR-COTRTUPC-035 F4 on shown details asks for confirmation and hides the Enter legend")
    void askDeleteConfirmation() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF4);
        assertThat(t.action()).isEqualTo('9');
        // COTRTUPC.cbl:151-152
        assertThat(t.info()).isEqualTo(info(0, "Delete this record ? Press F4 to confirm"));
        assertThat(t.screen().fkeys()).isEqualTo(Attribute.DFHBMDAR);
        assertThat(t.screen().fkey04()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.screen().fkey12()).isEqualTo(Attribute.DFHBMASB);
        assertThat(t.screen().trtypcd().attribute()).isEqualTo(Attribute.DFHBMPRF);
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
    }

    @Test
    @DisplayName("BR-COTRTUPC-036 the second F4 deletes the shown code and commits")
    void delete() {
        Terminal t = new Terminal();
        InMemoryTransactionTypeTable rows = (InMemoryTransactionTypeTable) t.table;
        rows.executeInsert(new TransactionType("08", "LATE FEE"));
        showing(t, "08");
        t.press(AidKey.DFHPF4);
        t.press(AidKey.DFHPF4, "09", NONE);
        assertThat(t.action()).isEqualTo('7');
        // COTRTUPC.cbl:153-154
        assertThat(t.info()).isEqualTo(info(11, "Delete successful."));
        assertThat(t.screen().trtypcd().value()).isEqualTo("08");
        assertThat(rows.find("08")).isEmpty();
        assertThat(rows.syncpoints()).isEqualTo(1);
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');
    }

    @Test
    @DisplayName("BR-COTRTUPC-037 BR-COTRTUPC-044 a delete blocked by category rows stays in state 8; Enter then abends")
    void deleteRestricted() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF4);
        t.press(AidKey.DFHPF4);
        // COTRTUPC.cbl:1641-1646 with SQLCODE -532 (line 1638) and DB2LTCAT.ctl:20 rows for code 01
        assertThat(t.error()).isEqualTo(error("Please delete associated child records first:SQLCODE : -532:\0\0             "));
        assertThat(t.action()).isEqualTo('8');
        assertThat(t.info()).isEqualTo(info(0, SEARCH_PROMPT));
        assertThat(t.screen().trtydsc().value()).isEqualTo(desc("PURCHASE"));
        assertThat(t.screen().trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
        ScreenReply reply = t.press(AidKey.DFHENTER);
        assertThat(reply).isInstanceOf(ScreenReply.Abended.class);
        ScreenReply.Abended abend = (ScreenReply.Abended) reply;
        // COTRTUPC.cbl:1074-1077, 1681-1682
        assertThat(abend.abcode()).isEqualTo("9999");
        assertThat(abend.abendData().sent()).isEqualTo("9999COTRTUPC" + " ".repeat(50) + Alphanumeric.move("UNEXPECTED DATA SCENARIO", 72));
    }

    @Test
    @DisplayName("BR-COTRTUPC-038 any other delete outcome (here +100) fails: code red, 'Changes unsuccessful'")
    void deleteFails() {
        Terminal t = new Terminal();
        InMemoryTransactionTypeTable rows = (InMemoryTransactionTypeTable) t.table;
        rows.executeInsert(new TransactionType("08", "LATE FEE"));
        showing(t, "08");
        t.press(AidKey.DFHPF4);
        rows.executeDelete("08");
        t.press(AidKey.DFHPF4);
        // COTRTUPC.cbl:1654-1658 with SQLCODE +100 (line 1489)
        assertThat(t.error()).isEqualTo(error("Delete failed with message:SQLCODE :  100:\0\0" + " ".repeat(31)));
        assertThat(t.action()).isEqualTo('6');
        assertThat(t.screen().trtypcd().color()).isEqualTo(Color.DFHRED);
        assertThat(t.info()).isEqualTo(info(10, "Changes unsuccessful"));
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');
    }

    @Test
    @DisplayName("BR-COTRTUPC-044 F5 on delete confirmation is accepted but no decision matches: abend 9999")
    void f5OnConfirmDeleteAbends() {
        Terminal t = showing(new Terminal(), "01");
        t.press(AidKey.DFHPF4);
        ScreenReply reply = t.press(AidKey.DFHPF5);
        assertThat(reply).isInstanceOf(ScreenReply.Abended.class);
        assertThat(((ScreenReply.Abended) reply).abendData().code()).isEqualTo("9999");
        assertThat(((InMemoryTransactionTypeTable) t.table).find("01")).isPresent();
    }

    @Test
    @DisplayName("BR-COTRTUPC-020 a failed read shows the SQL error and then behaves as not found")
    void readFails() {
        ScriptedTable table = new ScriptedTable();
        Terminal t = atSearchScreen(new Terminal(table));
        // SQLCODE -911, COTRTUPC.cbl:1561
        table.failSelect(SqlResult.of(SqlResult.LOCK_FAILURE, ""));
        t.press(AidKey.DFHENTER, "01", NONE);
        // COTRTUPC.cbl:1500-1504
        assertThat(t.error()).isEqualTo(error("Error accessing: TRANSACTION_TYPE table. SQLCODE: -911:\0\0" + " ".repeat(18)));
        assertThat(t.action()).isEqualTo('X');
        assertThat(t.info()).isEqualTo(info(4, "Press F05 to add. F12 to cancel"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-045 the post-save housekeeping never runs: a save leaves the card number as it was")
    void postSaveHousekeepingNeverRuns() {
        // app/data/ASCII/carddata.txt:1
        byte[] area = CommareaCodec.cardDemoLayout().blank()
                .withNumber("CDEMO-CARD-NUM", new BigDecimal("0500024453765740")).toBytes();
        Terminal t = new Terminal().startedWith(area);
        showing(t, "03");
        t.press(AidKey.DFHENTER, "03", "STORE CREDIT");
        t.press(AidKey.DFHPF5);
        t.press(AidKey.DFHENTER);
        assertThat(t.action()).isEqualTo('\0');
        assertThat(t.area().number("CDEMO-CARD-NUM")).isEqualByComparingTo("500024453765740");
    }
}
