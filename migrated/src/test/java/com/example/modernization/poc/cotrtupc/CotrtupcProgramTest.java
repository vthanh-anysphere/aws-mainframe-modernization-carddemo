package com.example.modernization.poc.cotrtupc;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.common.Cobol;
import com.example.modernization.facade.CicsContract.Ending;
import com.example.modernization.facade.CicsContract.FieldOut;
import com.example.modernization.facade.CicsContract.Request;
import com.example.modernization.facade.CicsContract.Response;
import com.example.modernization.shared.record.CardDemoCommArea;
import com.example.modernization.support.TestDatabase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CotrtupcProgramTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T17:42:05Z"), ZoneOffset.UTC);

    private JdbcTemplate jdbc;
    private CotrtupcProgram program;
    private Response last;

    @BeforeEach
    void setUp() {
        DataSource ds = TestDatabase.fresh();
        jdbc = new JdbcTemplate(ds);
        program = new CotrtupcProgram(new CotrtupcDao(ds), CLOCK);
    }

    // ------------------------------------------------------------------ conversation helpers

    private Response start() {
        last = program.handle(new Request("CTTU", "ENTER", null, null, Map.of()));
        return last;
    }

    /** Presses a key with the fields as shown on the last screen, except the ones overridden. */
    private Response press(String aid, String type, String desc) {
        Map<String, String> f = new HashMap<>();
        f.put("TRTYPCD", type != null ? type : value("TRTYPCD"));
        f.put("TRTYDSC", desc != null ? desc : value("TRTYDSC"));
        last = program.handle(new Request("CTTU", aid, last.commarea(), last.programState(), f));
        return last;
    }

    private Response press(String aid) {
        return press(aid, null, null);
    }

    private Response showRecord(String type) {
        start();
        return press("ENTER", type, null);
    }

    private FieldOut fld(String name) {
        return last.fields().get(name);
    }

    private String value(String name) {
        return fld(name).value();
    }

    private String state() {
        return (String) last.programState().get(CotrtupcProgram.CHANGE_ACTION);
    }

    private String errmsg() {
        return value("ERRMSG");
    }

    private static String centred(String info) {
        int mid = (40 - info.length()) / 2 + 1;
        return Cobol.pic(" ".repeat(mid - 1) + info, 45);
    }

    private String description(String code) {
        List<String> d = jdbc.queryForList("SELECT tr_description FROM transaction_type WHERE tr_type = ?", String.class, code);
        return d.isEmpty() ? null : d.get(0);
    }

    private void failOn(String event, String sqlState, String text) {
        jdbc.execute("CREATE FUNCTION fail_" + event.toLowerCase() + "() RETURNS trigger AS $$ BEGIN "
                + "RAISE EXCEPTION '" + text + "' USING ERRCODE = '" + sqlState + "'; END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER t_fail_" + event.toLowerCase() + " BEFORE " + event
                + " ON transaction_type FOR EACH ROW EXECUTE FUNCTION fail_" + event.toLowerCase() + "()");
    }

    // ------------------------------------------------------------------ approved rules

    @Test
    @DisplayName("BR-COTRTUPC-007 F13-F24 act as F1-F12 (F16 delete prompt, F24 cancel, F15 exit)")
    void br007_pfFolding() {
        showRecord("1");
        press("PF16");
        assertThat(state()).isEqualTo("9");
        assertThat(value("INFOMSG")).isEqualTo(centred("Delete this record ? Press F4 to confirm"));

        press("PF24");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Delete was cancelled", 78));

        press("PF15");
        assertThat(last.ending()).isEqualTo(Ending.XCTL);
        assertThat(last.xctlProgram()).isEqualTo("COADM01C");
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 a valid code is looked up and the record is remembered and shown")
    void br014_lookup() {
        showRecord("1");
        assertThat(state()).isEqualTo("S");
        assertThat(last.programState()).containsEntry(CotrtupcProgram.OLD_TYPE, "01")
                .containsEntry(CotrtupcProgram.OLD_DESC, Cobol.pic("PURCHASE", 50));
        assertThat(value("TRTYPCD")).isEqualTo("01");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("PURCHASE", 50));
        assertThat(errmsg()).isBlank();
        assertThat(fld("TRTYPCD").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").attributes()).containsExactly("UNPROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").cursor()).isTrue();
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter transaction type to be maintained"));
        assertThat(fld("FKEY04").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY12").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY05").attributes()).containsExactly("ASKIP", "DRK");
    }

    @Test
    @DisplayName("BR-COTRTUPC-016 unknown code offers to add it; Enter with the same code repeats the lookup")
    void br016_notFound() {
        showRecord("09");
        assertThat(state()).isEqualTo("X");
        assertThat(errmsg()).isEqualTo(Cobol.pic("No record found for this key in database", 78));
        assertThat(value("INFOMSG")).isEqualTo(centred("Press F05 to add. F12 to cancel"));
        assertThat(value("INFOMSG")).startsWith("    Press F05");
        assertThat(fld("TRTYPCD").color()).isEqualTo("RED");
        assertThat(fld("TRTYPCD").attributes()).contains("UNPROT");
        assertThat(fld("TRTYPCD").cursor()).isTrue();
        assertThat(fld("FKEY05").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY12").attributes()).containsExactly("ASKIP", "BRT");

        jdbc.update("INSERT INTO transaction_type VALUES ('09', 'LATE ARRIVAL')");
        press("ENTER", "09", null);
        assertThat(state()).isEqualTo("S");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("LATE ARRIVAL", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-019 F5 on the not-found prompt opens new-record entry")
    void br019_f5StartsAdd() {
        showRecord("09");
        press("PF5");
        assertThat(state()).isEqualTo("R");
        assertThat(value("TRTYPCD")).isEqualTo("09");
        assertThat(value("TRTYDSC")).isEmpty();
        assertThat(fld("TRTYPCD").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").attributes()).containsExactly("UNPROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").cursor()).isTrue();
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter new transaction type details."));
        assertThat(fld("FKEY12").attributes()).containsExactly("ASKIP", "BRT");

        press("ENTER", null, "Late fee");
        assertThat(state()).isEqualTo("N");
        press("PF5");
        assertThat(description("09")).isEqualTo(Cobol.pic("Late fee", 50));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes committed to database"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-021 a changed description that is empty, spaces or '*' is rejected")
    void br021_descriptionRequired() {
        showRecord("1");
        press("ENTER", null, "");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Transaction Desc must be supplied.", 78));

        showRecord("1");
        press("ENTER", null, "*");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Transaction Desc must be supplied.", 78));
        assertThat(state()).isEqualTo("E");
    }

    @Test
    @DisplayName("BR-COTRTUPC-024 failed description check: red, '*' when empty, cursor and info line")
    void br024_failedDescriptionScreen() {
        showRecord("1");
        press("ENTER", null, "   ");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("*", 50));
        assertThat(fld("TRTYDSC").color()).isEqualTo("RED");
        assertThat(fld("TRTYDSC").attributes()).contains("UNPROT");
        assertThat(fld("TRTYDSC").cursor()).isTrue();
        assertThat(value("INFOMSG")).isEqualTo(centred("Update transaction type details shown."));

        press("ENTER", null, "Bill-Pay");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Transaction Desc can have numbers or alphabets only.", 78));
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("Bill-Pay", 50));
        assertThat(fld("TRTYDSC").color()).isEqualTo("RED");
        assertThat(state()).isEqualTo("E");
    }

    @Test
    @DisplayName("BR-COTRTUPC-025 valid changes lock the screen and wait for F5; Enter only redisplays")
    void br025_confirmBeforeSave() {
        showRecord("1");
        press("ENTER", null, "Purchase X");
        assertThat(state()).isEqualTo("N");
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes validated.Press F5 to save"));
        assertThat(fld("TRTYPCD").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("FKEY05").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY12").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(description("01")).isEqualTo("PURCHASE");

        press("ENTER");
        assertThat(state()).isEqualTo("N");
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes validated.Press F5 to save"));
        assertThat(description("01")).isEqualTo("PURCHASE");

        press("PF5");
        assertThat(description("01")).isEqualTo(Cobol.pic("Purchase X", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-033 F4 on a shown record asks for confirmation")
    void br033_deleteConfirmation() {
        showRecord("1");
        press("PF4");
        assertThat(state()).isEqualTo("9");
        assertThat(value("INFOMSG")).isEqualTo(centred("Delete this record ? Press F4 to confirm"));
        assertThat(fld("TRTYPCD").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("TRTYDSC").attributes()).containsExactly("PROT", "NORM", "FSET");
        assertThat(fld("FKEYS").attributes()).containsExactly("UNPROT", "DRK");
        assertThat(fld("FKEY04").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY12").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(description("01")).isEqualTo("PURCHASE");

        press("ENTER");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Invalid key pressed", 78));
        assertThat(state()).isEqualTo("9");
    }

    @Test
    @DisplayName("BR-COTRTUPC-034 second F4 deletes; the next interaction returns to the search screen")
    void br034_delete() {
        jdbc.update("INSERT INTO transaction_type VALUES ('08', 'TO BE REMOVED')");
        showRecord("8");
        press("PF4");
        press("PF4");
        assertThat(description("08")).isNull();
        assertThat(state()).isEqualTo("7");
        assertThat(value("INFOMSG")).isEqualTo(centred("Delete successful."));
        assertThat(value("TRTYPCD")).isEqualTo("08");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("TO BE REMOVED", 50));

        press("ENTER", "03", null);
        assertThat(state()).isEqualTo("\0");
        assertThat(value("TRTYPCD")).isEmpty();
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter transaction type to be maintained"));
    }

    // ------------------------------------------------------------------ quirks and proposed rules

    @Test
    @DisplayName("BR-COTRTUPC-001 BR-COTRTUPC-002 BR-COTRTUPC-039 fresh start clears the commarea and shows the header")
    void freshStart() {
        CardDemoCommArea fromList = new CardDemoCommArea("CTLI", "COTRTLIC", "CTTU", "COTRTUPC", "USER0001", "U", 0,
                123L, "F", "M", "L", 42L, "Y", 99L, "CTRTLIA", "COTRTLI");
        last = program.handle(new Request("CTTU", "ENTER", fromList, Map.of(), Map.of()));
        assertThat(last.ending()).isEqualTo(Ending.RETURN_TRANSID);
        assertThat(last.nextTransactionId()).isEqualTo("CTTU");
        assertThat(last.commarea().userId()).isBlank();
        assertThat(last.commarea().fromProgram()).isBlank();
        assertThat(last.commarea().acctId()).isZero();
        assertThat(last.commarea().pgmContext()).isEqualTo(1);
        assertThat(state()).isEqualTo("\0");
        assertThat(value("TRTYPCD")).isEmpty();
        assertThat(fld("TRTYPCD").attributes()).containsExactly("UNPROT", "NORM", "FSET");
        assertThat(fld("TRTYPCD").cursor()).isTrue();
        assertThat(value("TITLE01")).isEqualTo("      AWS Mainframe Modernization       ");
        assertThat(value("TITLE02")).isEqualTo("              CardDemo                  ");
        assertThat(value("TRNNAME")).isEqualTo("CTTU");
        assertThat(value("PGMNAME")).isEqualTo("COTRTUPC");
        assertThat(value("CURDATE")).isEqualTo("12/17/26");
        assertThat(value("CURTIME")).isEqualTo("17:42:05");
        assertThat(value("INFOMSG")).isEqualTo(Cobol.pic("Enter transaction type to be maintained", 45));
        assertThat(fld("INFOMSG").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(value("FKEY06")).isEqualTo("F6=Add");
        assertThat(fld("FKEY06").attributes()).containsExactly("ASKIP", "DRK");
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 F3 goes to COADM01C/CA00 as admin with a first-entry commarea")
    void f3Exit() {
        showRecord("1");
        press("PF3");
        assertThat(last.ending()).isEqualTo(Ending.XCTL);
        assertThat(last.xctlProgram()).isEqualTo("COADM01C");
        CardDemoCommArea ca = last.commarea();
        assertThat(ca.toProgram()).isEqualTo("COADM01C");
        assertThat(ca.toTranId()).isEqualTo("CA00");
        assertThat(ca.fromProgram()).isEqualTo("COTRTUPC");
        assertThat(ca.fromTranId()).isEqualTo("CTTU");
        assertThat(ca.userType()).isEqualTo("A");
        assertThat(ca.pgmContext()).isZero();
        assertThat(ca.lastMap()).isEqualTo("CTRTUPA");
        assertThat(ca.lastMapset()).isEqualTo("COTRTUP");
    }

    @Test
    @DisplayName("BR-COTRTUPC-005 keys not valid in the state give 'Invalid key pressed'")
    void invalidKey() {
        start();
        press("PF7", "01", null);
        assertThat(errmsg()).isEqualTo(Cobol.pic("Invalid key pressed", 78));
        assertThat(state()).isEqualTo("\0");
        press("PA3", "01", null);
        assertThat(errmsg()).isEqualTo(Cobol.pic("Invalid key pressed", 78));
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 BR-COTRTUPC-010 BR-COTRTUPC-011 BR-COTRTUPC-013 type code checks keep the search screen")
    void typeCodeChecks() {
        start();
        press("ENTER", "  ", null);
        assertThat(errmsg()).isEqualTo(Cobol.pic("Tran Type code must be supplied.", 78));
        assertThat(value("TRTYPCD")).isEqualTo("* ");
        assertThat(fld("TRTYPCD").color()).isEqualTo("RED");

        press("ENTER", "AB", null);
        assertThat(errmsg()).isEqualTo(Cobol.pic("Tran Type code must be numeric.", 78));
        assertThat(value("TRTYPCD")).isEmpty();
        assertThat(fld("TRTYPCD").color()).isEqualTo("RED");
        assertThat(fld("TRTYPCD").attributes()).contains("UNPROT");
        assertThat(fld("TRTYPCD").cursor()).isTrue();
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter transaction type to be maintained"));

        press("ENTER", "00", null);
        assertThat(errmsg()).isEqualTo(Cobol.pic("Tran Type code must not be zero.", 78));
        assertThat(state()).isEqualTo("\0");
    }

    @Test
    @DisplayName("BR-COTRTUPC-012 sign and fraction are accepted then dropped: '-1' reads 01, '.5' reads 00")
    void typeCodeConversion() {
        showRecord("-1");
        assertThat(state()).isEqualTo("S");
        assertThat(value("TRTYPCD")).isEqualTo("01");

        showRecord(".5");
        assertThat(state()).isEqualTo("X");
        assertThat(value("TRTYPCD")).isEqualTo("00");

        showRecord("2.");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("PAYMENT", 50));
    }

    @Test
    @DisplayName("BR-COTRTUPC-017 a lookup database error is shown with the SQLERRML bytes and acts as not found")
    void lookupDbError() {
        start();
        jdbc.execute("ALTER TABLE transaction_type RENAME TO transaction_type_x");
        press("ENTER", "01", null);
        String prefix = "Error accessing: TRANSACTION_TYPE table. SQLCODE: -999:";
        String text = "relation \"transaction_type\" does not exist";
        String expected = prefix + "\u0000" + (char) text.length() + text;
        assertThat(errmsg()).isEqualTo(Cobol.pic(expected.substring(0, 75), 78));
        assertThat(state()).isEqualTo("X");
        assertThat(value("INFOMSG")).isEqualTo(centred("Press F05 to add. F12 to cancel"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-018 any code typed on the not-found screen is looked up again, unconverted")
    void differentCodeOnNotFound() {
        showRecord("09");
        press("ENTER", "02", null);
        assertThat(state()).isEqualTo("S");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("PAYMENT", 50));

        showRecord("09");
        press("ENTER", "2", null);
        assertThat(state()).isEqualTo("X");
        assertThat(value("TRTYPCD")).isEqualTo("2 ");
        assertThat(errmsg()).isEqualTo(Cobol.pic("No record found for this key in database", 78));
        press("PF5");
        press("ENTER", null, "Odd code");
        press("PF5");
        assertThat(description("2 ")).isEqualTo(Cobol.pic("Odd code", 50));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM transaction_type WHERE tr_type = '2'", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("BR-COTRTUPC-020 case-only change is 'No change detected'")
    void caseInsensitiveCompare() {
        showRecord("1");
        press("ENTER", null, "  purchase");
        assertThat(errmsg()).isEqualTo(Cobol.pic("No change detected with respect to values fetched.", 78));
        assertThat(state()).isEqualTo("S");
        assertThat(fld("TRTYDSC").cursor()).isTrue();
        assertThat(description("01")).isEqualTo("PURCHASE");
    }

    @Test
    @DisplayName("BR-COTRTUPC-026 F12 on the confirmation cancels; original values shown, then Enter gives no change")
    void cancelUpdate() {
        showRecord("1");
        press("ENTER", null, "Changed");
        press("PF12");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Update was cancelled", 78));
        assertThat(state()).isEqualTo("B");
        assertThat(value("TRTYDSC")).isEqualTo(Cobol.pic("PURCHASE", 50));
        assertThat(fld("TRTYDSC").attributes()).contains("UNPROT");
        assertThat(value("INFOMSG")).isEqualTo(centred("Update transaction type details shown."));

        press("ENTER");
        assertThat(errmsg()).isEqualTo(Cobol.pic("No change detected with respect to values fetched.", 78));
        assertThat(state()).isEqualTo("E");
    }

    @Test
    @DisplayName("BR-COTRTUPC-026 F12 on a new record's confirmation shows the search screen, then resets")
    void cancelNewRecord() {
        showRecord("09");
        press("PF5");
        press("ENTER", null, "New one");
        press("PF12");
        assertThat(state()).isEqualTo("B");
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter transaction type to be maintained"));
        assertThat(fld("TRTYPCD").cursor()).isTrue();
        press("ENTER", "01", null);
        assertThat(state()).isEqualTo("\0");
        assertThat(description("09")).isNull();
    }

    @Test
    @DisplayName("BR-COTRTUPC-037 F12 on the delete confirmation cancels to an empty search screen")
    void cancelDelete() {
        showRecord("1");
        press("PF4");
        press("PF12");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Delete was cancelled", 78));
        assertThat(state()).isEqualTo("\0");
        assertThat(value("TRTYPCD")).isEmpty();
        assertThat(description("01")).isEqualTo("PURCHASE");
    }

    @Test
    @DisplayName("BR-COTRTUPC-028 saved description is padded to 50 characters")
    void paddedDescription() {
        showRecord("2");
        press("ENTER", null, "  Pay  ment  ");
        press("PF5");
        assertThat(description("02")).isEqualTo(Cobol.pic("Pay  ment", 50)).hasSize(50);
        assertThat(state()).isEqualTo("C");
        assertThat(fld("TRTYPCD").cursor()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTUPC-029 save re-creates a record deleted after it was displayed")
    void upsertRecreatesDeletedRow() {
        jdbc.update("INSERT INTO transaction_type VALUES ('08', 'ORIGINAL')");
        showRecord("08");
        press("ENTER", null, "Edited");
        jdbc.update("DELETE FROM transaction_type WHERE tr_type = '08'");
        press("PF5");
        assertThat(description("08")).isEqualTo(Cobol.pic("Edited", 50));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes committed to database"));
    }

    @Test
    @DisplayName("BR-COTRTUPC-030 -911 on save: 'Could not lock record for update', then back to search")
    void lockError() {
        showRecord("1");
        press("ENTER", null, "Locked");
        failOn("UPDATE", "55P03", "lock timeout");
        press("PF5");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Could not lock record for update", 78));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes unsuccessful"));
        assertThat(state()).isEqualTo("L");
        press("ENTER");
        assertThat(state()).isEqualTo("\0");
    }

    @Test
    @DisplayName("BR-COTRTUPC-031 failed update still says 'Changes committed to database'")
    void failedSaveSaysCommitted() {
        showRecord("1");
        press("ENTER", null, "Fails");
        failOn("UPDATE", "P0001", "boom on update");
        press("PF5");
        String expected = "Error updating: TRANSACTION_TYPE Table. SQLCODE: -999:" + "\u0000\u000e" + "boom on update";
        assertThat(errmsg()).isEqualTo(Cobol.pic(expected, 78));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes committed to database"));
        assertThat(state()).isEqualTo("C");
        assertThat(description("01")).isEqualTo("PURCHASE");
    }

    @Test
    @DisplayName("BR-COTRTUPC-031 failed insert shows the UPDATE's +100 code and still says committed")
    void failedInsertShowsUpdateCode() {
        showRecord("09");
        press("PF5");
        press("ENTER", null, "Never stored");
        failOn("INSERT", "P0001", "insert refused");
        press("PF5");
        String expected = "Error inserting record into: TRANSACTION_TYPE Table. SQLCODE:  100:" + "\u0000\u000e" + "insert refused";
        assertThat(errmsg()).isEqualTo(Cobol.pic(expected.substring(0, 75), 78));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes committed to database"));
        assertThat(description("09")).isNull();
    }

    @Test
    @DisplayName("BR-COTRTUPC-035 BR-COTRTUPC-038 delete blocked by categories sticks in state 8; Enter then abends 9999")
    void blockedDeleteThenAbend() {
        showRecord("1");
        press("PF4");
        press("PF4");
        assertThat(description("01")).isEqualTo("PURCHASE");
        assertThat(state()).isEqualTo("8");
        assertThat(errmsg()).startsWith("Please delete associated child records first:SQLCODE : -532:\u0000");
        assertThat(errmsg().substring(75)).isEqualTo("   ");
        assertThat(value("INFOMSG")).isEqualTo(centred("Enter transaction type to be maintained"));
        assertThat(fld("FKEYS").attributes()).containsExactly("ASKIP", "BRT");
        assertThat(fld("FKEY04").attributes()).containsExactly("ASKIP", "DRK");
        assertThat(fld("TRTYDSC").attributes()).containsExactly("PROT", "NORM", "FSET");

        press("ENTER");
        assertThat(last.ending()).isEqualTo(Ending.ABEND);
        assertThat(last.abendCode()).isEqualTo("9999");
        assertThat(last.text()).isEqualTo("9999" + "COTRTUPC" + " ".repeat(50) + Cobol.pic("UNEXPECTED DATA SCENARIO", 72));
    }

    @Test
    @DisplayName("BR-COTRTUPC-038 F5 on the delete confirmation abends 9999")
    void f5OnDeleteConfirmAbends() {
        showRecord("1");
        press("PF4");
        press("PF5");
        assertThat(last.ending()).isEqualTo(Ending.ABEND);
        assertThat(last.abendCode()).isEqualTo("9999");
        assertThat(description("01")).isEqualTo("PURCHASE");
    }

    @Test
    @DisplayName("BR-COTRTUPC-036 delete of a row already gone fails with +100, red code, then resets")
    void deleteNotFound() {
        jdbc.update("INSERT INTO transaction_type VALUES ('08', 'GONE SOON')");
        showRecord("08");
        press("PF4");
        jdbc.update("DELETE FROM transaction_type WHERE tr_type = '08'");
        press("PF4");
        assertThat(state()).isEqualTo("6");
        assertThat(errmsg()).isEqualTo(Cobol.pic("Delete failed with message:SQLCODE :  100:\u0000\u0000", 78));
        assertThat(value("INFOMSG")).isEqualTo(centred("Changes unsuccessful"));
        assertThat(fld("TRTYPCD").color()).isEqualTo("RED");
        press("ENTER");
        assertThat(state()).isEqualTo("\0");
    }
}
