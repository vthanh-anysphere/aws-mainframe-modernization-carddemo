package com.example.modernization.poc.cotrtlic;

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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class CotrtlicProgramTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T17:42:05Z"), ZoneOffset.UTC);
    private static final List<String> SEED = List.of("01", "02", "03", "04", "05", "06", "07");

    private DataSource ds;
    private JdbcTemplate jdbc;
    private CotrtlicProgram program;

    @BeforeEach
    void setUp() {
        ds = TestDatabase.fresh();
        jdbc = new JdbcTemplate(ds);
        program = new CotrtlicProgram(new CotrtlicDao(ds), CLOCK);
    }

    // ------------------------------------------------------------------ helpers

    private Response start() {
        return program.handle(new Request("CTLI", "ENTER", null, null, null));
    }

    private Response fromAdminMenu(String aid) {
        CardDemoCommArea ca = CardDemoCommArea.initial().withFrom("CA00", "COADM01C")
                .withUserType("A").withPgmContext(CardDemoCommArea.PGM_ENTER);
        return program.handle(new Request("CTLI", aid, ca, null, null));
    }

    /** The terminal sends back every FSET field as displayed, with {@code overrides} typed over it. */
    private Response press(Response prev, String aid, String... overrides) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String name : CotrtlicProgram.MAP_FIELDS) {
            if (name.equals("TRTYPE") || name.equals("TRDESC") || name.startsWith("TRTSEL")
                    || name.startsWith("TRTTYP") || name.startsWith("TRTYPD")) {
                fields.put(name, prev.fields().get(name).value());
            }
        }
        for (int i = 0; i < overrides.length; i += 2) {
            fields.put(overrides[i], overrides[i + 1]);
        }
        return program.handle(new Request("CTLI", aid, prev.commarea(), prev.programState(), fields));
    }

    private static FieldOut f(Response r, String name) {
        return r.fields().get(name);
    }

    private static String v(Response r, String name) {
        return f(r, name).value();
    }

    private static String msg(Response r) {
        return v(r, "ERRMSG").trim();
    }

    private static List<String> codes(Response r) {
        List<String> c = new ArrayList<>();
        for (int i = 1; i <= 7; i++) {
            c.add(v(r, "TRTTYP" + i));
        }
        return c;
    }

    /** 2500-SETUP-MESSAGE centring: start = (45 - length) / 2 + 1. */
    private static String centred(String text) {
        return Cobol.pic(" ".repeat((45 - text.length()) / 2) + text, 45);
    }

    private void addTypes(int from, int to) {
        for (int n = from; n <= to; n++) {
            jdbc.update("INSERT INTO transaction_type VALUES (?, ?)", String.format("%02d", n), "TYPE " + n);
        }
    }

    private String description(String code) {
        List<String> d = jdbc.queryForList("SELECT tr_description FROM transaction_type WHERE tr_type = ?",
                String.class, code);
        return d.isEmpty() ? null : d.get(0);
    }

    private static List<String> range(int from, int to) {
        List<String> c = new ArrayList<>();
        for (int n = from; n <= to; n++) {
            c.add(String.format("%02d", n));
        }
        return c;
    }

    // ------------------------------------------------------------------ approved rules

    @Test
    @DisplayName("BR-COTRTLIC-014 F8 shows the next 7 rows from the look-ahead code, page + 1, selections cleared")
    void br014_pageDown() {
        addTypes(8, 20);
        Response p1 = start();
        assertThat(codes(p1)).isEqualTo(SEED);
        assertThat(p1.programState()).containsEntry("lastTrCode", "08").containsEntry("nextPageInd", "Y");

        Response p2 = press(p1, "PF8", "TRTSEL3", "D");
        assertThat(codes(p2)).isEqualTo(range(8, 14));
        assertThat(v(p2, "PAGENO")).isEqualTo("2  ");
        assertThat(v(p2, "TRTSEL3")).isEqualTo(" ");
        assertThat(p2.programState()).containsEntry("deleteFlag", " ").containsEntry("lastTrCode", "15");
        assertThat(v(p2, "INFOMSG")).isEqualTo(centred(CotrtlicProgram.INFORM_REC_ACTIONS));
    }

    @Test
    @DisplayName("BR-COTRTLIC-014 F8 with no next page re-reads the same page")
    void br014_noNextPage() {
        Response p1 = start();
        assertThat(p1.programState().get("nextPageInd")).isEqualTo("\u0000");
        Response again = press(p1, "PF8");
        assertThat(codes(again)).isEqualTo(SEED);
        assertThat(v(again, "PAGENO")).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-017 F7 on page 1 re-reads from the first code with 'No previous pages to display'")
    void br017_pageUpOnFirstPage() {
        addTypes(8, 9);
        Response p1 = start();
        Response r = press(p1, "PF7");
        assertThat(msg(r)).isEqualTo("No previous pages to display");
        assertThat(codes(r)).isEqualTo(SEED);
        assertThat(v(r, "PAGENO")).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-021 two row actions are rejected and every valid action row is red")
    void br021_onlyOneAction() {
        Response r = press(start(), "ENTER", "TRTSEL2", "D", "TRTSEL5", "U");
        assertThat(msg(r)).isEqualTo("Please select only 1 action");
        assertThat(f(r, "TRTSEL2").color()).isEqualTo("RED");
        assertThat(f(r, "TRTSEL5").color()).isEqualTo("RED");
        assertThat(f(r, "TRTSEL2").cursor()).isTrue();
        assertThat(r.programState()).containsEntry("deleteFlag", " ").containsEntry("updateFlag", " ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-021 'Please select only 1 action' wins over 'Action code selected is invalid'")
    void br021_precedenceOverInvalid() {
        Response r = press(start(), "ENTER", "TRTSEL2", "X", "TRTSEL4", "D");
        assertThat(msg(r)).isEqualTo("Please select only 1 action");
        assertThat(f(r, "TRTSEL2").color()).isEqualTo("RED");
        assertThat(f(r, "TRTSEL4").color()).isEqualTo("RED");
        assertThat(f(r, "TRTTYP4").color()).isEqualTo("DEFAULT");
    }

    @Test
    @DisplayName("BR-COTRTLIC-022 empty rows are protected, descriptions read-only, filter errors lock all rows")
    void br022_protection() {
        Response r = press(start(), "ENTER", "TRDESC", "PAY");
        assertThat(codes(r)).containsExactly("02", "", "", "", "", "", "");
        assertThat(f(r, "TRTSEL1").attributes()).containsExactlyInAnyOrder("UNPROT", "NORM", "FSET");
        for (int i = 2; i <= 7; i++) {
            assertThat(f(r, "TRTSEL" + i).attributes()).containsExactlyInAnyOrder("PROT", "NORM");
        }
        for (int i = 1; i <= 7; i++) {
            assertThat(f(r, "TRTYPD" + i).attributes()).containsExactlyInAnyOrder("PROT", "NORM", "FSET");
        }

        Response bad = press(start(), "ENTER", "TRTYPE", "ab");
        for (int i = 1; i <= 7; i++) {
            assertThat(f(bad, "TRTSEL" + i).attributes()).containsExactlyInAnyOrder("PROT", "NORM");
        }
        Response none = press(start(), "ENTER", "TRDESC", "NOTHING LIKE THIS");
        assertThat(msg(none)).isEqualTo("No Records found for these filter conditions");
        assertThat(f(none, "TRTSEL1").attributes()).containsExactlyInAnyOrder("PROT", "NORM");
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 Enter with one 'D' highlights the row, prompts for F10 and leaves a delete pending")
    void br024_deletePrompt() {
        Response r = press(start(), "ENTER", "TRTSEL3", "D");
        assertThat(v(r, "INFOMSG")).isEqualTo(centred("Delete HIGHLIGHTED row ? Press F10 to confirm"));
        assertThat(f(r, "INFOMSG").color()).isEqualTo("NEUTRAL");
        assertThat(f(r, "TRTTYP3").color()).isEqualTo("NEUTRAL");
        assertThat(f(r, "TRTYPD3").color()).isEqualTo("NEUTRAL");
        assertThat(f(r, "TRTSEL3").cursor()).isTrue();
        assertThat(f(r, "TRTYPE").cursor()).isFalse();
        assertThat(v(r, "TRTSEL3")).isEqualTo("D");
        assertThat(r.programState()).containsEntry("deleteFlag", "Y").containsEntry("rowSelected", 3);
        assertThat(msg(r)).isEmpty();
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 F10 after the prompt deletes; the row stays on screen and the context resets")
    void br024_br025_confirmedDelete() {
        addTypes(8, 8);
        Response filtered = press(start(), "ENTER", "TRTYPE", "08");
        assertThat(codes(filtered).get(0)).isEqualTo("08");
        Response prompt = press(filtered, "ENTER", "TRTSEL1", "D");
        assertThat(v(prompt, "INFOMSG")).isEqualTo(centred(CotrtlicProgram.INFORM_DELETE));

        Response done = press(prompt, "PF10");
        assertThat(description("08")).isNull();
        assertThat(v(done, "INFOMSG")).isEqualTo(centred("HIGHLIGHTED row deleted.Hit Enter to continue"));
        assertThat(v(done, "TRTTYP1")).isEqualTo("08");
        assertThat(v(done, "TRTSEL1")).isEqualTo(" ");
        assertThat(done.programState()).containsEntry("typeCd", "  ").containsEntry("screenNum", 1)
                .containsEntry("deleteFlag", " ");
        assertThat(done.commarea().userType()).isEqualTo(" ");
        assertThat(done.commarea().fromProgram()).isEqualTo("COTRTLIC");
    }

    @Test
    @DisplayName("BR-COTRTLIC-027 Enter with one 'U' opens the description for editing and prompts for F10")
    void br027_updatePrompt() {
        Response r = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "NEW PAYMENT");
        assertThat(v(r, "INFOMSG")).isEqualTo(centred("Update HIGHLIGHTED row. Press F10 to save"));
        assertThat(f(r, "TRTYPD2").attributes()).containsExactlyInAnyOrder("UNPROT", "NORM", "FSET");
        assertThat(f(r, "TRTYPD2").cursor()).isTrue();
        assertThat(f(r, "TRTYPD2").color()).isEqualTo("DEFAULT");
        assertThat(f(r, "TRTTYP2").color()).isEqualTo("NEUTRAL");
        assertThat(v(r, "TRTYPD2")).isEqualTo(Cobol.pic("NEW PAYMENT", 50));
        assertThat(r.programState()).containsEntry("updateFlag", "Y");
        assertThat(description("02")).isEqualTo("PAYMENT");
    }

    @Test
    @DisplayName("BR-COTRTLIC-027 an invalid description is red and a blanked one shows '*'")
    void br027_invalidAndBlank() {
        Response bad = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "PAY-MENT");
        assertThat(msg(bad)).isEqualTo("Transaction Desc can have numbers or alphabets only.");
        assertThat(f(bad, "TRTYPD2").color()).isEqualTo("RED");
        assertThat(v(bad, "TRTYPD2")).isEqualTo(Cobol.pic("PAY-MENT", 50));

        Response blank = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "");
        assertThat(msg(blank)).isEqualTo("Transaction Desc must be supplied.");
        assertThat(v(blank, "TRTYPD2")).isEqualTo(Cobol.pic("*", 50));
        assertThat(f(blank, "TRTYPD2").color()).isEqualTo("RED");
    }

    @Test
    @DisplayName("BR-COTRTLIC-035 info line is centred at (45 - length) / 2 + 1")
    void br035_centring() {
        Response r = start();
        assertThat(v(r, "INFOMSG")).isEqualTo("  Type U to update, D to delete any record   ");
        assertThat(f(r, "INFOMSG").color()).isEqualTo("NEUTRAL");
    }

    @Test
    @DisplayName("BR-COTRTLIC-035 info line is blank on filter errors and with 'No records found for this search condition.'")
    void br035_suppressed() {
        Response bad = press(start(), "ENTER", "TRTYPE", "5");
        assertThat(v(bad, "INFOMSG")).isBlank();

        jdbc.update("DELETE FROM transaction_type_category");
        jdbc.update("DELETE FROM transaction_type");
        Response empty = start();
        assertThat(msg(empty)).isEqualTo("No records found for this search condition.");
        assertThat(v(empty, "INFOMSG")).isBlank();
    }

    @Test
    @DisplayName("BR-COTRTLIC-035 update success outranks the other info texts")
    void br035_updateSuccess() {
        Response prompt = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "PAYMENTS NEW");
        Response saved = press(prompt, "PF10");
        assertThat(v(saved, "INFOMSG")).isEqualTo(centred("HIGHLIGHTED row was updated"));
    }

    @Test
    @DisplayName("BR-COTRTLIC-037 filters are skipped and blue while a row action is selected")
    void br037_filtersLocked() {
        Response typed = press(start(), "ENTER", "TRTYPE", "02", "TRDESC", "PAY");
        assertThat(v(typed, "TRTYPE")).isEqualTo("02");
        assertThat(f(typed, "TRTYPE").attributes()).containsExactlyInAnyOrder("UNPROT", "NORM", "FSET");
        assertThat(v(typed, "TRDESC")).isEqualTo(Cobol.pic("PAY", 50));
        assertThat(f(typed, "TRTYPE").cursor()).isTrue();

        Response locked = press(typed, "ENTER", "TRTSEL1", "D");
        assertThat(f(locked, "TRTYPE").attributes()).containsExactlyInAnyOrder("ASKIP", "NORM", "FSET");
        assertThat(f(locked, "TRTYPE").color()).isEqualTo("BLUE");
        assertThat(f(locked, "TRDESC").attributes()).containsExactlyInAnyOrder("ASKIP", "NORM", "FSET");
        assertThat(f(locked, "TRDESC").color()).isEqualTo("BLUE");
        assertThat(f(locked, "TRTYPE").cursor()).isFalse();
    }

    @Test
    @DisplayName("BR-COTRTLIC-037 first arrival from the Admin menu shows empty filters, cursor on the type filter")
    void br037_fromAdminMenu() {
        Response r = fromAdminMenu("ENTER");
        assertThat(v(r, "TRTYPE")).isEmpty();
        assertThat(v(r, "TRDESC")).isEmpty();
        assertThat(f(r, "TRTYPE").attributes()).containsExactlyInAnyOrder("UNPROT", "NORM", "FSET");
        assertThat(f(r, "TRTYPE").cursor()).isTrue();
        assertThat(codes(r)).isEqualTo(SEED);
    }

    @Test
    @DisplayName("BR-COTRTLIC-037 a filter in error is red with the cursor on it")
    void br037_filterError() {
        Response r = press(start(), "ENTER", "TRTYPE", "a1");
        assertThat(msg(r)).isEqualTo("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER");
        assertThat(f(r, "TRTYPE").color()).isEqualTo("RED");
        assertThat(f(r, "TRTYPE").cursor()).isTrue();
        assertThat(v(r, "TRTYPE")).isEqualTo("a1");
    }

    @Test
    @DisplayName("BR-COTRTLIC-038 each display re-arms CTLI and carries the list context in the COMMAREA")
    void br038_stateKept() {
        addTypes(8, 9);
        Response r = start();
        assertThat(r.ending()).isEqualTo(Ending.RETURN_TRANSID);
        assertThat(r.nextTransactionId()).isEqualTo("CTLI");
        assertThat(r.mapset()).isEqualTo("COTRTLI");
        assertThat(r.map()).isEqualTo("CTRTLIA");
        assertThat(r.commarea().fromTranId()).isEqualTo("CTLI");
        assertThat(r.commarea().fromProgram()).isEqualTo("COTRTLIC");
        assertThat(r.commarea().lastMapset()).isEqualTo("COTRTLI");
        assertThat(r.commarea().userType()).isEqualTo("A");
        assertThat(r.programState())
                .containsEntry("firstTrCode", "01").containsEntry("lastTrCode", "08")
                .containsEntry("screenNum", 1).containsEntry("lastPageDisplayed", 9)
                .containsEntry("nextPageInd", "Y").containsEntry("rowSelected", 0)
                .containsEntry("typeCd", "  ");
        assertThat((List<?>) r.programState().get("rowCodes")).isEqualTo(SEED);

        Response p2 = press(r, "PF8");
        assertThat(codes(p2)).containsExactly("08", "09", "", "", "", "", "");
        assertThat(p2.programState()).containsEntry("screenNum", 2).containsEntry("firstTrCode", "08");
    }

    // ------------------------------------------------------------------ quirks and proposed rules

    @Test
    @DisplayName("BR-COTRTLIC-018 page counter is PIC 9(1): F8 from page 9 shows page 1, then F7 says no previous pages")
    void br018_pageCounterWrap() {
        addTypes(8, 99);
        Response r = start();
        for (int i = 0; i < 8; i++) {
            r = press(r, "PF8");
        }
        assertThat(v(r, "PAGENO")).isEqualTo("9  ");
        assertThat(codes(r)).isEqualTo(range(57, 63));

        Response wrapped = press(r, "PF8");
        assertThat(v(wrapped, "PAGENO")).isEqualTo("1  ");
        assertThat(codes(wrapped)).isEqualTo(range(64, 70));

        Response back = press(wrapped, "PF7");
        assertThat(msg(back)).isEqualTo("No previous pages to display");
        assertThat(codes(back)).isEqualTo(range(64, 70));
    }

    @Test
    @DisplayName("BR-COTRTLIC-030 F10 stores the trimmed description padded to 50 (bind length 50)")
    void br030_paddedUpdate() {
        Response prompt = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "  PAYMENTS NEW  ");
        Response saved = press(prompt, "PF10");
        assertThat(description("02")).isEqualTo(Cobol.pic("PAYMENTS NEW", 50)).hasSize(50);
        assertThat(v(saved, "TRTSEL2")).isEqualTo(" ");
        assertThat(f(saved, "TRTSEL2").cursor()).isTrue();
        assertThat(saved.programState()).containsEntry("updateFlag", "\u0000");
    }

    @Test
    @DisplayName("BR-COTRTLIC-032 database messages are cut to 75 characters (delete of a parent row, -532)")
    void br032_messageTruncation() {
        Response prompt = press(start(), "ENTER", "TRTSEL1", "D");
        Response failed = press(prompt, "PF10");
        String errmsg = v(failed, "ERRMSG");
        String prefix = "Please delete associated child records first: SQLCODE: -532 ";
        assertThat(errmsg).hasSize(78).startsWith(prefix).endsWith("   ");
        assertThat(errmsg.substring(prefix.length(), 75)).isNotBlank();
        assertThat(description("01")).isEqualTo("PURCHASE");
        assertThat(failed.programState()).containsEntry("deleteFlag", "Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-011 a filter typed with a row action on the same Enter keeps the action (edit order)")
    void br011_filterChangeOrdering() {
        Response r = press(start(), "ENTER", "TRTYPE", "05", "TRTSEL1", "D");
        assertThat(codes(r).get(0)).isEqualTo("05");
        assertThat(v(r, "TRTSEL1")).isEqualTo("D");
        assertThat(r.programState()).containsEntry("deleteFlag", "Y").containsEntry("typeCd", "05");
        assertThat(v(r, "INFOMSG")).isBlank();

        Response f10 = press(r, "PF10");
        assertThat(msg(f10)).startsWith("Please delete associated child records first: SQLCODE: -532");
    }

    @Test
    @DisplayName("BR-COTRTLIC-023 changing U to D on the same row and pressing F10 deletes without a prompt")
    void br023_actionSwapRunsWithoutPrompt() {
        addTypes(8, 8);
        Response filtered = press(start(), "ENTER", "TRTYPE", "08");
        Response prompt = press(filtered, "ENTER", "TRTSEL1", "U");
        assertThat(prompt.programState()).containsEntry("updateFlag", "Y");
        Response f10 = press(prompt, "PF10", "TRTSEL1", "D");
        assertThat(description("08")).isNull();
        assertThat(v(f10, "INFOMSG")).isEqualTo(centred(CotrtlicProgram.INFORM_DELETE_SUCCESS));
    }

    @Test
    @DisplayName("BR-COTRTLIC-029 unchanged description (ignoring case) is reported but F10 still saves the new casing")
    void br029_noChangeNotBlocking() {
        Response prompt = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "payment");
        assertThat(msg(prompt)).isEqualTo("No change detected with respect to database values.");
        assertThat(v(prompt, "INFOMSG")).isEqualTo(centred(CotrtlicProgram.INFORM_UPDATE));
        assertThat(v(prompt, "TRTYPD2")).isEqualTo(Cobol.pic("PAYMENT", 50));
        Response saved = press(prompt, "PF10", "TRTYPD2", "payment");
        assertThat(description("02")).isEqualTo(Cobol.pic("payment", 50));
        assertThat(msg(saved)).isEqualTo("No change detected with respect to database values.");
    }

    @Test
    @DisplayName("BR-COTRTLIC-015 end of list: first F8 'No more pages for these search conditions', second 'No more pages to display'")
    void br015_endOfList() {
        Response p1 = start();
        Response once = press(p1, "PF8");
        assertThat(msg(once)).isEqualTo("No more pages for these search conditions");
        assertThat(once.programState()).containsEntry("lastPageDisplayed", 0);
        Response twice = press(once, "PF8");
        assertThat(msg(twice)).isEqualTo("No more pages to display");
        Response enter = press(twice, "ENTER");
        assertThat(enter.programState()).containsEntry("lastPageDisplayed", 9);
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 F7 reads the previous 7 codes backwards and shows them ascending")
    void br016_pageUp() {
        addTypes(8, 20);
        Response p2 = press(start(), "PF8");
        Response p1 = press(p2, "PF7");
        assertThat(codes(p1)).isEqualTo(SEED);
        assertThat(v(p1, "PAGENO")).isEqualTo("1  ");
        assertThat(msg(p1)).isEqualTo("No previous pages to display");
        assertThat(p1.programState()).containsEntry("firstTrCode", "01").containsEntry("lastTrCode", "08")
                .containsEntry("nextPageInd", "Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 F7 that lands on page 1 always shows 'No previous pages to display'")
    void br016_landingOnFirstPageMessage() {
        addTypes(8, 20);
        Response p2 = press(start(), "PF8");
        jdbc.update("DELETE FROM transaction_type_category WHERE trc_type_code IN ('01', '02')");
        jdbc.update("DELETE FROM transaction_type WHERE tr_type IN ('01', '02')");
        Response p1 = press(p2, "PF7");
        assertThat(msg(p1)).isEqualTo("No previous pages to display");
        assertThat(codes(p1)).containsExactly("", "", "03", "04", "05", "06", "07");
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 fewer than 7 earlier rows: +100 is reported as a backward fetch error")
    void br016_shortBackwardRead() {
        addTypes(8, 20);
        Response p3 = press(press(start(), "PF8"), "PF8");
        assertThat(codes(p3).get(0)).isEqualTo("15");
        jdbc.update("DELETE FROM transaction_type_category");
        jdbc.update("DELETE FROM transaction_type WHERE tr_type <= '10'");
        Response p2 = press(p3, "PF7");
        assertThat(msg(p2)).startsWith("Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100");
        assertThat(codes(p2)).containsExactly("", "", "", "11", "12", "13", "14");
        assertThat(v(p2, "PAGENO")).isEqualTo("2  ");
        assertThat(p2.programState()).containsEntry("firstTrCode", "15");
    }

    @Test
    @DisplayName("BR-COTRTLIC-009 '00' means no type filter; a valid code filters exactly")
    void br009_typeFilter() {
        Response zero = press(start(), "ENTER", "TRTYPE", "00");
        assertThat(codes(zero)).isEqualTo(SEED);
        assertThat(v(zero, "TRTYPE")).isEmpty();
        Response four = press(start(), "ENTER", "TRTYPE", "04");
        assertThat(codes(four)).containsExactly("04", "", "", "", "", "", "");
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 description filter is a case-sensitive LIKE with user wildcards")
    void br010_descriptionFilter() {
        Response r = press(start(), "ENTER", "TRDESC", "RE_");
        assertThat(codes(r)).containsExactly("03", "05", "06", "", "", "", "");
        Response lower = press(start(), "ENTER", "TRDESC", "pay");
        assertThat(msg(lower)).isEqualTo("No Records found for these filter conditions");
        assertThat(f(lower, "TRDESC").color()).isEqualTo("RED");
        assertThat(f(lower, "TRDESC").cursor()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-020 lower-case action code is invalid")
    void br020_invalidAction() {
        Response r = press(start(), "ENTER", "TRTSEL4", "d");
        assertThat(msg(r)).isEqualTo("Action code selected is invalid");
        assertThat(f(r, "TRTSEL4").color()).isEqualTo("RED");
        assertThat(f(r, "TRTSEL4").cursor()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-004 F3 transfers to COADM01C / CA00 as administrator")
    void br004_exit() {
        Response r = press(start(), "PF3");
        assertThat(r.ending()).isEqualTo(Ending.XCTL);
        assertThat(r.xctlProgram()).isEqualTo("COADM01C");
        assertThat(r.commarea().toTranId()).isEqualTo("CA00");
        assertThat(r.commarea().toProgram()).isEqualTo("COADM01C");
        assertThat(r.commarea().fromProgram()).isEqualTo("COTRTLIC");
        assertThat(r.commarea().userType()).isEqualTo("A");
        assertThat(r.commarea().pgmContext()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 F2 transfers to COTRTUPC as a regular user; not on first arrival from the menu")
    void br005_add() {
        Response r = press(start(), "PF2");
        assertThat(r.ending()).isEqualTo(Ending.XCTL);
        assertThat(r.xctlProgram()).isEqualTo("COTRTUPC");
        assertThat(r.commarea().toProgram()).isEqualTo("COTRTUPC");
        assertThat(r.commarea().userType()).isEqualTo("U");

        Response menu = fromAdminMenu("PF2");
        assertThat(menu.ending()).isEqualTo(Ending.RETURN_TRANSID);
    }

    @Test
    @DisplayName("BR-COTRTLIC-003 unsupported keys and F10 with nothing pending act as Enter; PF20 is F8")
    void br003_keys() {
        addTypes(8, 9);
        Response p1 = start();
        assertThat(codes(press(p1, "PF5"))).isEqualTo(SEED);
        assertThat(codes(press(p1, "PF10"))).isEqualTo(SEED);
        assertThat(codes(press(p1, "PF20")).get(0)).isEqualTo("08");
    }

    @Test
    @DisplayName("BR-COTRTLIC-036 header shows titles, CTLI, COTRTLIC, MM/DD/YY and HH:MM:SS")
    void br036_header() {
        Response r = start();
        assertThat(v(r, "TITLE01")).isEqualTo("      AWS Mainframe Modernization       ");
        assertThat(v(r, "TITLE02")).isEqualTo("              CardDemo                  ");
        assertThat(v(r, "TRNNAME")).isEqualTo("CTLI");
        assertThat(v(r, "PGMNAME")).isEqualTo("COTRTLIC");
        assertThat(v(r, "CURDATE")).isEqualTo("12/17/26");
        assertThat(v(r, "CURTIME")).isEqualTo("17:42:05");
    }

    @Test
    @DisplayName("BR-COTRTLIC-006 database unavailable ends the conversation with plain text")
    void br006_db2Failure() {
        CotrtlicDao failing = new CotrtlicDao(ds) {
            @Override
            public Outcome primingQuery() {
                return new Outcome(-999, "connection refused");
            }
        };
        Response r = new CotrtlicProgram(failing, CLOCK).handle(new Request("CTLI", "ENTER", null, null, null));
        assertThat(r.ending()).isEqualTo(Ending.END);
        assertThat(r.text()).hasSize(800).startsWith("Db2 access failure. SQLCODE: -999 connection refused");
    }

    @Test
    @DisplayName("BR-COTRTLIC-031 deadlock on update is an input error and the update stays pending")
    void br031_deadlock() {
        CotrtlicDao locked = new CotrtlicDao(ds) {
            @Override
            public Outcome updateDescription(String trType, String description) {
                return new Outcome(-911, "lock timeout");
            }
        };
        program = new CotrtlicProgram(locked, CLOCK);
        Response prompt = press(start(), "ENTER", "TRTSEL2", "U", "TRTYPD2", "NEW PAYMENT");
        Response r = press(prompt, "PF10");
        assertThat(msg(r)).isEqualTo("Deadlock. Someone else updating ? SQLCODE: -911 lock timeout");
        assertThat(r.programState()).containsEntry("updateFlag", "Y");
        assertThat(f(r, "TRTYPE").cursor()).isFalse();
    }

    @Test
    @DisplayName("BR-COTRTLIC-012 a failed count is hidden behind 'No Records found for these filter conditions'")
    void br012_countFailureHidden() {
        CotrtlicDao broken = new CotrtlicDao(ds) {
            @Override
            public Count countMatching(char typeFlag, String typeFilter, char descFlag, String descFilter) {
                return new Count(-999, "boom", 0);
            }
        };
        program = new CotrtlicProgram(broken, CLOCK);
        Response r = press(start(), "ENTER", "TRTYPE", "01");
        assertThat(msg(r)).isEqualTo("No Records found for these filter conditions");
    }

    @Test
    @DisplayName("BR-COTRTLIC-002 returning from CTTU with F3 restarts the list on page 1")
    void br002_backFromAdd() {
        addTypes(8, 20);
        Response p2 = press(start(), "PF8");
        CardDemoCommArea fromAdd = p2.commarea().withFrom("CTTU", "COTRTUPC");
        Response r = program.handle(new Request("CTLI", "PF3", fromAdd, p2.programState(), Map.of()));
        assertThat(r.ending()).isEqualTo(Ending.RETURN_TRANSID);
        assertThat(codes(r)).isEqualTo(SEED);
        assertThat(v(r, "PAGENO")).isEqualTo("1  ");
    }
}
