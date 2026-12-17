package com.example.modernization.poc.cotrtlic;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.poc.common.ScreenExchange.Aid;
import com.example.modernization.poc.common.ScreenExchange.Next;
import com.example.modernization.poc.common.ScreenExchange.Request;
import com.example.modernization.poc.common.ScreenExchange.Response;
import com.example.modernization.shared.cobol.Pic;
import com.example.modernization.shared.record.CardDemoCommarea;
import com.example.modernization.shared.record.ScreenText;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CotrtlicTest {

    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-17T07:13:05Z"), ZoneOffset.UTC);
    static final String LOW1 = "\u0000";

    /** Plays the 3270: sends back every FSET field as displayed, plus what the user types. */
    static final class Terminal {
        static final List<String> INPUT_FIELDS = inputFields();

        final InMemoryCotrtlicRepository repo;
        final Cotrtlic program;
        CardDemoCommarea commarea;
        Object state;
        Map<String, String> screen = Map.of();

        Terminal(InMemoryCotrtlicRepository repo) {
            this(repo, new CotrtlicDsntiac());
        }

        Terminal(InMemoryCotrtlicRepository repo, CotrtlicDsntiac dsntiac) {
            this.repo = repo;
            this.program = new Cotrtlic(repo, CLOCK, dsntiac);
        }

        private static List<String> inputFields() {
            List<String> l = new java.util.ArrayList<>(List.of("TRTYPE", "TRDESC"));
            for (int i = 1; i <= 7; i++) {
                l.add("TRTSEL" + i);
                l.add("TRTTYP" + i);
                l.add("TRTYPD" + i);
            }
            return l;
        }

        Response start() {
            return apply(new Request(Aid.ENTER, Map.of(), null, null, true));
        }

        Response arrive(Aid aid, CardDemoCommarea ca, Object st) {
            return apply(new Request(aid, Map.of(), ca, st, false));
        }

        Response press(Aid aid, String... typed) {
            Map<String, String> f = new LinkedHashMap<>();
            for (String name : INPUT_FIELDS) {
                if (screen.containsKey(name)) {
                    f.put(name, screen.get(name));
                }
            }
            for (int i = 0; i < typed.length; i += 2) {
                f.put(typed[i], typed[i + 1]);
            }
            return apply(new Request(aid, f, commarea, state, false));
        }

        Response apply(Request r) {
            Response resp = program.handle(r);
            if (resp.next() == Next.RETURN_TRANSID) {
                commarea = resp.commarea();
                state = resp.programState();
                screen = resp.fields();
            }
            return resp;
        }

        CotrtlicState state() {
            return (CotrtlicState) state;
        }
    }

    static String x(String s, int n) {
        return Pic.x(s, n);
    }

    static CardDemoCommarea fromAdminMenu() {
        CardDemoCommarea c = new CardDemoCommarea();
        c.fromTranid = "CA00";
        c.fromProgram = "COADM01C";
        c.userId = "ADMIN001";
        c.userType = 'A';
        c.pgmContext = CardDemoCommarea.PGM_ENTER;
        return c;
    }

    static void assertRows(Map<String, String> f, String... codes) {
        for (int i = 1; i <= 7; i++) {
            String expected = i <= codes.length ? codes[i - 1] : "  ";
            assertThat(f.get("TRTTYP" + i)).as("TRTTYP" + i).isEqualTo(expected);
        }
    }

    // ------------------------------------------------------------------ entry and navigation

    @Test
    @DisplayName("BR-COTRTLIC-001 BR-COTRTLIC-039 BR-COTRTLIC-013 start without commarea lists page 1 as admin")
    void startWithoutContext() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        Response r = t.start();

        assertThat(r.next()).isEqualTo(Next.RETURN_TRANSID);
        assertThat(r.transid()).isEqualTo("CTLI");
        Map<String, String> f = r.fields();
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");
        assertThat(f.get("TRTYPD1")).isEqualTo(x("PURCHASE", 50));
        assertThat(f.get("TRTYPD6")).isEqualTo(x("REVERAL", 50));
        assertThat(f.get("TRTSEL1")).isEqualTo(" ");
        assertThat(f.get("TRTSEL1.attr")).isEqualTo("UNPROT");
        assertThat(f.get("TRTYPD1.attr")).isEqualTo("PROT");
        assertThat(f.get("TRTSELA")).isEqualTo(" ");
        assertThat(f.get("TRTDSCA")).isEqualTo(x("", 50));
        assertThat(f.get("TRTYPE")).isEqualTo("  ");
        assertThat(f.get("TRDESC")).isEqualTo(x("", 50));
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
        assertThat(f.get("ERRMSG")).isEqualTo(x("", 78));
        assertThat(f.get("INFOMSG")).isEqualTo("  Type U to update, D to delete any record   ");
        assertThat(f.get("INFOMSG.color")).isEqualTo("NEUTRAL");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPE");

        CardDemoCommarea c = r.commarea();
        assertThat(c.userType).isEqualTo('A');
        assertThat(c.fromTranid).isEqualTo("CTLI");
        assertThat(c.fromProgram).isEqualTo("COTRTLIC");
        assertThat(c.lastMap).isEqualTo("CTRTLIA");
        assertThat(c.lastMapset).isEqualTo("COTRTLI");
        assertThat(c.pgmContext).isEqualTo(CardDemoCommarea.PGM_ENTER);

        CotrtlicState s = t.state();
        assertThat(s.screenNum).isEqualTo(1);
        assertThat(s.firstTrCode).isEqualTo("01");
        assertThat(s.lastTrCode).isEqualTo("07");
        assertThat(s.nextPageInd).isEqualTo(LOW1);
        assertThat(s.lastPageDisplayed).isEqualTo(9);
    }

    @Test
    @DisplayName("BR-COTRTLIC-001 entry from the admin menu forgets old list state and keeps the user")
    void entryFromAdminMenuResets() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        CotrtlicState stale = CotrtlicState.initialized();
        stale.screenNum = 3;
        stale.typeCd = "05";
        stale.firstTrCode = "15";
        stale.deleteFlag = "Y";
        Response r = t.arrive(Aid.ENTER, fromAdminMenu(), stale);

        assertRows(r.fields(), "01", "02", "03", "04", "05", "06", "07");
        assertThat(r.fields().get("PAGENO")).isEqualTo("1  ");
        assertThat(r.fields().get("TRTYPE.attr")).isEqualTo("UNPROT");
        assertThat(r.fields().get("TRTYPE.color")).isEqualTo("DEFAULT");
        assertThat(r.commarea().userId).isEqualTo("ADMIN001");
        assertThat(r.commarea().fromProgram).isEqualTo("COTRTLIC");
        assertThat(t.state().typeCd).isEqualTo("  ");
        assertThat(t.state().deleteFlag).isEqualTo(" ");
        assertThat(t.state().nextPageInd).isEqualTo("Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 F3 back from CTTU restarts the list as Enter on page 1")
    void returnFromAddScreen() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        CardDemoCommarea c = new CardDemoCommarea();
        c.fromTranid = "CTTU";
        c.fromProgram = "COTRTUPC";
        c.userType = 'U';
        c.pgmContext = CardDemoCommarea.PGM_ENTER;
        CotrtlicState stale = CotrtlicState.initialized();
        stale.screenNum = 2;
        stale.firstTrCode = "08";
        Response r = t.arrive(Aid.PF3, c, stale);

        assertThat(r.next()).isEqualTo(Next.RETURN_TRANSID);
        assertThat(r.fields().get("PAGENO")).isEqualTo("1  ");
        assertRows(r.fields(), "01", "02", "03", "04", "05", "06", "07");
        assertThat(r.commarea().fromProgram).isEqualTo("COTRTLIC");
    }

    @Test
    @DisplayName("BR-COTRTLIC-038 header shows CTLI, COTRTLIC, titles, mm/dd/yy and hh:mm:ss")
    void header() {
        Map<String, String> f = new Terminal(InMemoryCotrtlicRepository.seeded()).start().fields();
        assertThat(f.get("TRNNAME")).isEqualTo("CTLI");
        assertThat(f.get("PGMNAME")).isEqualTo("COTRTLIC");
        assertThat(f.get("TITLE01")).isEqualTo(ScreenText.TITLE01);
        assertThat(f.get("TITLE02")).isEqualTo(ScreenText.TITLE02);
        assertThat(f.get("CURDATE")).isEqualTo("12/17/26");
        assertThat(f.get("CURTIME")).isEqualTo("07:13:05");
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-003 BR-COTRTLIC-039 F3 transfers to COADM01C as admin")
    void f3ExitsToAdminMenu() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        t.start();
        Response r = t.press(Aid.PF3);
        assertThat(r.next()).isEqualTo(Next.XCTL);
        assertThat(r.program()).isEqualTo("COADM01C");
        CardDemoCommarea c = r.commarea();
        assertThat(c.toProgram).isEqualTo("COADM01C");
        assertThat(c.toTranid).isEqualTo("CA00");
        assertThat(c.fromProgram).isEqualTo("COTRTLIC");
        assertThat(c.fromTranid).isEqualTo("CTLI");
        assertThat(c.userType).isEqualTo('A');
        assertThat(c.pgmContext).isEqualTo(CardDemoCommarea.PGM_ENTER);
        assertThat(c.lastMap).isEqualTo("CTRTLIA");
        assertThat(c.lastMapset).isEqualTo("COTRTLI");
    }

    @Test
    @DisplayName("BR-COTRTLIC-004 F2 transfers to COTRTUPC with user type U; not on first display from menu")
    void f2GoesToAddScreen() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        Response first = t.arrive(Aid.PF2, fromAdminMenu(), null);
        assertThat(first.next()).isEqualTo(Next.RETURN_TRANSID);
        assertRows(first.fields(), "01", "02", "03", "04", "05", "06", "07");

        Response r = t.press(Aid.PF2);
        assertThat(r.next()).isEqualTo(Next.XCTL);
        assertThat(r.program()).isEqualTo("COTRTUPC");
        assertThat(r.commarea().toProgram).isEqualTo("COTRTUPC");
        assertThat(r.commarea().userType).isEqualTo('U');
        assertThat(r.commarea().fromProgram).isEqualTo("COTRTLIC");
        assertThat(r.commarea().lastMap).isEqualTo("CTRTLIA");
    }

    @Test
    @DisplayName("BR-COTRTLIC-002 PF13-24 map to PF1-12; other keys and F10 with nothing pending act as Enter")
    void pfKeyMapping() {
        assertThat(Cotrtlic.storePfKey("PF20")).isEqualTo(Aid.PF8);
        assertThat(Cotrtlic.storePfKey("PF15")).isEqualTo(Aid.PF3);
        assertThat(Cotrtlic.storePfKey("PF22")).isEqualTo(Aid.PF10);
        assertThat(Cotrtlic.storePfKey("ENTER")).isEqualTo(Aid.ENTER);
        assertThat(Cotrtlic.storePfKey("PF25")).isNull();

        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.numbered(16);
        Terminal t = new Terminal(repo);
        t.start();
        Response r = t.press(Aid.PF5);
        assertThat(r.fields().get("PAGENO")).isEqualTo("1  ");
        assertRows(r.fields(), "01", "02", "03", "04", "05", "06", "07");

        r = t.press(Aid.PF10, "TRTSEL1", "D");
        assertThat(repo.types).containsKey("01");
        assertThat(r.fields().get("INFOMSG")).isEqualTo(Cotrtlic.INFO_DELETE);
    }

    @Test
    @DisplayName("BR-COTRTLIC-006 Db2 down: plain 800-byte text and the conversation ends")
    void primingFailure() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        repo.primingSqlcode = -924;
        Response r = new Terminal(repo).start();
        assertThat(r.next()).isEqualTo(Next.RETURN_END);
        assertThat(r.plainText()).hasSize(800);
        assertThat(r.plainText()).isEqualTo(x("Db2 access failure. SQLCODE: -924 DSNTIAC CD12", 800));
        assertThat(repo.calls).containsExactly("PRIMING");
    }

    // ------------------------------------------------------------------ filters

    @Test
    @DisplayName("BR-COTRTLIC-007 type filter must be 2 digits: red, rows locked, no re-read")
    void invalidTypeFilter() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        repo.calls.clear();
        Map<String, String> f = t.press(Aid.ENTER, "TRTYPE", "AB").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER", 78));
        assertThat(f.get("TRTYPE")).isEqualTo("AB");
        assertThat(f.get("TRTYPE.color")).isEqualTo("RED");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPE");
        assertThat(f.get("TRTSEL1.attr")).isEqualTo("PROT");
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");
        assertThat(repo.calls).containsExactly("PRIMING");
    }

    @Test
    @DisplayName("BR-COTRTLIC-008 a changed type filter restarts paging on page 1")
    void typeFilterChangeRestartsPaging() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        t.press(Aid.PF8);
        assertThat(t.state().screenNum).isEqualTo(2);
        Map<String, String> f = t.press(Aid.ENTER, "TRTYPE", "12").fields();
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
        assertRows(f, "12");
        assertThat(f.get("TRTYPE")).isEqualTo("12");
        assertThat(t.state().typeCd).isEqualTo("12");
        assertThat(t.state().firstTrCode).isEqualTo("12");

        f = t.press(Aid.ENTER, "TRTYPE", "00").fields();
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");
        assertThat(f.get("TRTYPE")).isEqualTo("  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-009 a changed description filter restarts paging and matches LIKE %text%")
    void descriptionFilterChange() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        t.press(Aid.PF8);
        Map<String, String> f = t.press(Aid.ENTER, "TRDESC", "  TYPE 1").fields();
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
        assertRows(f, "10", "11", "12", "13", "14", "15", "16");
        assertThat(f.get("TRDESC")).isEqualTo(x("  TYPE 1", 50));
        assertThat(t.state().typeDesc).isEqualTo(x("  TYPE 1", 50));

        f = t.press(Aid.ENTER, "TRDESC", "TYPE _5").fields();
        assertRows(f, "05", "15");
    }

    @Test
    @DisplayName("BR-COTRTLIC-009 BR-COTRTLIC-011 description match is case-sensitive; zero matches reject the filter")
    void caseSensitiveDescriptionFilter() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRDESC", "type").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No Records found for these filter conditions", 78));
        assertThat(f.get("TRDESC.color")).isEqualTo("RED");
        assertThat(f.get("CURSOR")).isEqualTo("TRDESC");
    }

    @Test
    @DisplayName("BR-COTRTLIC-011 zero-count filter: message, filter red, rows locked and old rows kept")
    void zeroCountFilter() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        repo.calls.clear();
        Map<String, String> f = t.press(Aid.ENTER, "TRTYPE", "99").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No Records found for these filter conditions", 78));
        assertThat(f.get("TRTYPE")).isEqualTo("99");
        assertThat(f.get("TRTYPE.color")).isEqualTo("RED");
        assertThat(f.get("TRTSEL3.attr")).isEqualTo("PROT");
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");
        assertThat(repo.calls).containsExactly("COUNT", "PRIMING");
    }

    @Test
    @DisplayName("BR-COTRTLIC-012 a failing COUNT is reported as no records for the filters")
    void countErrorMasked() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        repo.countSqlcode = -904;
        Map<String, String> f = t.press(Aid.ENTER, "TRTYPE", "03").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No Records found for these filter conditions", 78));
    }

    // ------------------------------------------------------------------ paging

    @Test
    @DisplayName("BR-COTRTLIC-014 look-ahead row makes the 8th code the next start key")
    void lookAhead() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        assertThat(t.state().lastTrCode).isEqualTo("08");
        assertThat(t.state().nextPageInd).isEqualTo("Y");

        Terminal seven = new Terminal(InMemoryCotrtlicRepository.seeded());
        seven.start();
        assertThat(seven.state().nextPageInd).isEqualTo(LOW1);
        assertThat(seven.state().lastTrCode).isEqualTo("07");
    }

    @Test
    @DisplayName("BR-COTRTLIC-015 F8 pages forward; at the end 'No more pages...' then 'No more pages to display'")
    void pageDown() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        Map<String, String> f = t.press(Aid.PF8, "TRTSEL2", "D").fields();
        assertThat(f.get("PAGENO")).isEqualTo("2  ");
        assertRows(f, "08", "09", "10", "11", "12", "13", "14");
        assertThat(f.get("TRTSEL2")).isEqualTo(" ");
        assertThat(f.get("ERRMSG")).isEqualTo(x("", 78));

        f = t.press(Aid.PF8).fields();
        assertThat(f.get("PAGENO")).isEqualTo("3  ");
        assertRows(f, "15", "16");
        assertThat(f.get("TRTSEL3.attr")).isEqualTo("PROT");
        assertThat(f.get("ERRMSG")).isEqualTo(x("No more pages for these search conditions", 78));
        assertThat(f.get("INFOMSG")).isEqualTo("  Type U to update, D to delete any record   ");

        f = t.press(Aid.PF8).fields();
        assertThat(f.get("PAGENO")).isEqualTo("3  ");
        assertRows(f, "15", "16");
        assertThat(f.get("ERRMSG")).isEqualTo(x("No more pages to display", 78));
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
    }

    @Test
    @DisplayName("BR-COTRTLIC-015 F8 on a single page shows both end-of-list messages in turn")
    void pageDownOnSinglePage() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        t.start();
        Map<String, String> f = t.press(Aid.PF8).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No more pages for these search conditions", 78));
        assertThat(f.get("INFOMSG")).isEqualTo("  Type U to update, D to delete any record   ");
        f = t.press(Aid.PF8).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No more pages to display", 78));
        f = t.press(Aid.ENTER).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("", 78));
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 F7 on page 1 says no previous pages; F7 later reads backwards ascending")
    void pageUp() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        Map<String, String> f = t.press(Aid.PF7).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No previous pages to display", 78));
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");

        t.press(Aid.PF8);
        t.press(Aid.PF8);
        f = t.press(Aid.PF7, "TRTSEL1", "U").fields();
        assertThat(f.get("PAGENO")).isEqualTo("2  ");
        assertRows(f, "08", "09", "10", "11", "12", "13", "14");
        assertThat(f.get("TRTSEL1")).isEqualTo(" ");
        assertThat(t.state().firstTrCode).isEqualTo("08");
        assertThat(t.state().lastTrCode).isEqualTo("15");
        assertThat(t.state().nextPageInd).isEqualTo("Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-017 backward read with fewer than 7 rows reports SQLCODE 100 as an error")
    void backwardEndOfData() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.numbered(16);
        Terminal t = new Terminal(repo);
        t.start();
        t.press(Aid.PF8);
        t.press(Aid.PF8);
        for (int i = 1; i <= 10; i++) {
            repo.types.remove(String.format("%02d", i));
        }
        Map<String, String> f = t.press(Aid.PF7).fields();
        assertThat(f.get("PAGENO")).isEqualTo("2  ");
        assertRows(f, "  ", "  ", "  ", "11", "12", "13", "14");
        assertThat(f.get("ERRMSG"))
                .isEqualTo(x("Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100 DSNTIAC CD12", 78));
        assertThat(t.state().firstTrCode).isEqualTo("15");
    }

    @Test
    @DisplayName("BR-COTRTLIC-018 page number wraps after 9 and the 10th page counts as page 1")
    void pageNumberWrap() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(70));
        t.start();
        Map<String, String> f = null;
        for (int i = 0; i < 9; i++) {
            f = t.press(Aid.PF8).fields();
        }
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
        assertRows(f, "64", "65", "66", "67", "68", "69", "70");
        f = t.press(Aid.PF7).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No previous pages to display", 78));
        assertRows(f, "64", "65", "66", "67", "68", "69", "70");
    }

    @Test
    @DisplayName("BR-COTRTLIC-034 empty first page: 'No records found...' and no info line")
    void noRecords() {
        Map<String, String> f = new Terminal(new InMemoryCotrtlicRepository()).start().fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No records found for this search condition.", 78));
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
        assertThat(f.get("INFOMSG.color")).isEqualTo("DARK");
        assertRows(f);
    }

    @Test
    @DisplayName("BR-COTRTLIC-037 look-ahead fetch error keeps next page; early fetch error says 'close'")
    void fetchErrors() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.numbered(16);
        repo.forwardFailAtFetch = 7;
        repo.forwardFailSqlcode = -904;
        Terminal t = new Terminal(repo);
        Map<String, String> f = t.start().fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("C-TR-TYPE-FORWARD fetch SQLCODE: -904 DSNTIAC CD12", 78));
        assertRows(f, "01", "02", "03", "04", "05", "06", "07");
        assertThat(t.state().nextPageInd).isEqualTo("Y");

        repo.forwardFailAtFetch = 3;
        f = new Terminal(repo).start().fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("C-TR-TYPE-FORWARD close SQLCODE: -904 DSNTIAC CD12", 78));
        assertRows(f, "01", "02", "03");
    }

    // ------------------------------------------------------------------ selections

    @Test
    @DisplayName("BR-COTRTLIC-020 more than one action: rows red, 'Please select only 1 action', nothing deleted")
    void moreThanOneAction() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL1", "D", "TRTSEL3", "U").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Please select only 1 action", 78));
        assertThat(f.get("TRTSEL1.color")).isEqualTo("RED");
        assertThat(f.get("TRTSEL3.color")).isEqualTo("RED");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL1");
        assertThat(t.state().deleteFlag).isEqualTo(" ");
        assertThat(repo.types).hasSize(7);
    }

    @Test
    @DisplayName("BR-COTRTLIC-019 BR-COTRTLIC-021 invalid code message, overwritten by 'only 1 action' and by filter errors")
    void messagePrecedence() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL2", "x").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Action code selected is invalid", 78));
        assertThat(f.get("TRTSEL2.color")).isEqualTo("RED");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL2");

        f = t.press(Aid.ENTER, "TRTSEL2", "X", "TRTSEL5", "D").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Please select only 1 action", 78));

        f = t.press(Aid.ENTER, "TRTSEL2", "X", "TRTSEL5", " ", "TRTYPE", "AB").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER", 78));

        f = t.press(Aid.ENTER, "TRTSEL2", " ", "TRTYPE", "AB", "TRDESC", "ZZZ").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No Records found for these filter conditions", 78));
        assertThat(f.get("TRTYPE.color")).isEqualTo("RED");
        assertThat(f.get("TRDESC.color")).isEqualTo("RED");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPE");
    }

    @Test
    @DisplayName("BR-COTRTLIC-022 D or U typed before F7/F8 is ignored on the new page")
    void pagingIgnoresSelections() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.numbered(16));
        t.start();
        Map<String, String> f = t.press(Aid.PF8, "TRTSEL2", "D").fields();
        for (int i = 1; i <= 7; i++) {
            assertThat(f.get("TRTSEL" + i)).isEqualTo(" ");
        }
        assertThat(f.get("INFOMSG")).isEqualTo("  Type U to update, D to delete any record   ");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPE");
        assertThat(t.state().deleteFlag).isEqualTo(" ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-023 BR-COTRTLIC-025 BR-COTRTLIC-026 D+Enter prompts, F10 deletes and clears the session")
    void deleteWithConfirmation() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.arrive(Aid.ENTER, fromAdminMenu(), null);
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL2", "D").fields();
        assertThat(f.get("INFOMSG")).isEqualTo("Delete HIGHLIGHTED row ? Press F10 to confirm");
        assertThat(f.get("TRTTYP2.color")).isEqualTo("NEUTRAL");
        assertThat(f.get("TRTYPD2.color")).isEqualTo("NEUTRAL");
        assertThat(f.get("TRTSEL2")).isEqualTo("D");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL2");
        assertThat(f.get("TRTYPE.attr")).isEqualTo("ASKIP");
        assertThat(t.state().deleteFlag).isEqualTo("Y");
        assertThat(repo.types).containsKey("02");

        Response r = t.press(Aid.PF10);
        f = r.fields();
        assertThat(repo.types).doesNotContainKey("02");
        assertThat(f.get("INFOMSG")).isEqualTo("HIGHLIGHTED row deleted.Hit Enter to continue");
        assertThat(f.get("TRTTYP2")).isEqualTo("02");
        assertThat(f.get("TRTYPD2")).isEqualTo(x("PAYMENT", 50));
        assertThat(f.get("TRTSEL2")).isEqualTo(" ");
        assertThat(f.get("ERRMSG")).isEqualTo(x("", 78));
        assertThat(r.commarea().userId).isEmpty();
        assertThat(r.commarea().userType).isEqualTo(' ');
        assertThat(r.commarea().fromProgram).isEqualTo("COTRTLIC");
        assertThat(t.state().screenNum).isEqualTo(1);
        assertThat(t.state().deleteFlag).isEqualTo(" ");

        f = t.press(Aid.ENTER, "TRTSEL2", " ").fields();
        assertRows(f, "01", "03", "04", "05", "06", "07");
        assertThat(f.get("PAGENO")).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 F10 after a different row is selected or a filter changed acts as Enter")
    void f10TreatedAsEnter() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        t.press(Aid.ENTER, "TRTSEL2", "D");
        Map<String, String> f = t.press(Aid.PF10, "TRTSEL2", " ", "TRTSEL3", "D").fields();
        assertThat(repo.types).containsKeys("02", "03");
        assertThat(f.get("INFOMSG")).isEqualTo("Delete HIGHLIGHTED row ? Press F10 to confirm");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL3");

        f = t.press(Aid.PF10, "TRDESC", "CREDIT").fields();
        assertThat(repo.types).containsKey("03");
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 FK restrict (-532) and other delete failures keep the delete pending")
    void deleteFailures() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        repo.referencedByCategories.add("01");
        Terminal t = new Terminal(repo);
        t.start();
        t.press(Aid.ENTER, "TRTSEL1", "D");
        Map<String, String> f = t.press(Aid.PF10).fields();
        assertThat(f.get("ERRMSG"))
                .isEqualTo(x("Please delete associated child records first: SQLCODE: -532 DSNTIAC CD12", 78));
        assertThat(t.state().deleteFlag).isEqualTo("Y");
        assertThat(repo.types).containsKey("01");

        repo.deleteSqlcode = -904;
        f = t.press(Aid.PF10).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Delete failed with message: SQLCODE: -904 DSNTIAC CD12", 78));
        assertThat(t.state().deleteFlag).isEqualTo("Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-027 swapping U for D on the pending row deletes without a delete prompt")
    void stickyPendingMarker() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        t.press(Aid.ENTER, "TRTSEL2", "U", "TRTYPD2", "NEW PAYMENT");
        assertThat(t.state().updateFlag).isEqualTo("Y");
        Map<String, String> f = t.press(Aid.PF10, "TRTSEL2", "D").fields();
        assertThat(repo.types).doesNotContainKey("02");
        assertThat(f.get("INFOMSG")).isEqualTo("HIGHLIGHTED row deleted.Hit Enter to continue");
    }

    @Test
    @DisplayName("BR-COTRTLIC-028 BR-COTRTLIC-031 BR-COTRTLIC-032 U+Enter opens the description, F10 saves it padded to 50")
    void updateWithConfirmation() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL3", "U", "TRTYPD3", "  CREDIT ADJ").fields();
        assertThat(f.get("INFOMSG")).isEqualTo("  Update HIGHLIGHTED row. Press F10 to save  ");
        assertThat(f.get("TRTYPD3")).isEqualTo(x("CREDIT ADJ", 50));
        assertThat(f.get("TRTYPD3.attr")).isEqualTo("UNPROT");
        assertThat(f.get("TRTYPD2.attr")).isEqualTo("PROT");
        assertThat(f.get("TRTTYP3.color")).isEqualTo("NEUTRAL");
        assertThat(f.get("TRTYPD3.color")).isEqualTo("DEFAULT");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPD3");
        assertThat(t.state().updateFlag).isEqualTo("Y");
        assertThat(repo.types.get("03")).isEqualTo("CREDIT");

        f = t.press(Aid.PF10).fields();
        assertThat(repo.types.get("03")).isEqualTo(x("CREDIT ADJ", 50)).hasSize(50);
        assertThat(f.get("INFOMSG")).isEqualTo("         HIGHLIGHTED row was updated         ");
        assertThat(f.get("TRTSEL3")).isEqualTo(" ");
        assertThat(f.get("TRTYPD3.attr")).isEqualTo("PROT");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL3");
        assertThat(t.state().updateFlag).isEqualTo(LOW1);
    }

    @Test
    @DisplayName("BR-COTRTLIC-029 description must be supplied and alphanumeric")
    void descriptionEdits() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL3", "U", "TRTYPD3", "CREDIT-ADJ").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Transaction Desc can have numbers or alphabets only.", 78));
        assertThat(f.get("TRTYPD3.color")).isEqualTo("RED");
        assertThat(f.get("TRTYPD3")).isEqualTo(x("CREDIT-ADJ", 50));
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPD3");

        f = t.press(Aid.ENTER, "TRTSEL3", "U", "TRTYPD3", "   ").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Transaction Desc must be supplied.", 78));
        assertThat(f.get("TRTYPD3")).isEqualTo(x("*", 50));
    }

    @Test
    @DisplayName("BR-COTRTLIC-030 case-only change says 'No change detected' yet F10 saves it")
    void caseOnlyChange() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTSEL1", "U", "TRTYPD1", "purchase").fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("No change detected with respect to database values.", 78));
        assertThat(f.get("INFOMSG")).isEqualTo("  Update HIGHLIGHTED row. Press F10 to save  ");
        assertThat(f.get("TRTYPD1")).isEqualTo(x("PURCHASE", 50));

        f = t.press(Aid.PF10, "TRTYPD1", "purchase").fields();
        assertThat(repo.types.get("01")).isEqualTo(x("purchase", 50));
        assertThat(f.get("ERRMSG")).isEqualTo(x("No change detected with respect to database values.", 78));
        assertThat(f.get("INFOMSG")).isEqualTo("         HIGHLIGHTED row was updated         ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-031 update not found, deadlock and other failures keep the update pending")
    void updateFailures() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        t.press(Aid.ENTER, "TRTSEL2", "U", "TRTYPD2", "PAYMENT IN");

        repo.updateSqlcode = 100;
        Map<String, String> f = t.press(Aid.PF10).fields();
        assertThat(f.get("ERRMSG"))
                .isEqualTo(x("Record not found. Deleted by others ? SQLCODE:  100 DSNTIAC CD12", 78));
        assertThat(t.state().updateFlag).isEqualTo("Y");

        repo.updateSqlcode = -911;
        f = t.press(Aid.PF10).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Deadlock. Someone else updating ? SQLCODE: -911 DSNTIAC CD12", 78));

        repo.updateSqlcode = -904;
        f = t.press(Aid.PF10).fields();
        assertThat(f.get("ERRMSG")).isEqualTo(x("Update failed with SQLCODE: -904 DSNTIAC CD12", 78));
        assertThat(t.state().updateFlag).isEqualTo("Y");
    }

    @Test
    @DisplayName("BR-COTRTLIC-033 filters turn blue and protected when an action is typed")
    void filterAttributes() {
        Terminal t = new Terminal(InMemoryCotrtlicRepository.seeded());
        t.arrive(Aid.ENTER, fromAdminMenu(), null);
        Map<String, String> f = t.press(Aid.ENTER, "TRDESC", "A").fields();
        assertThat(f.get("TRDESC")).isEqualTo(x("A", 50));
        assertThat(f.get("TRDESC.attr")).isEqualTo("UNPROT");
        assertThat(f.get("CURSOR")).isEqualTo("TRTYPE");

        f = t.press(Aid.ENTER, "TRTSEL1", "D").fields();
        assertThat(f.get("TRTYPE.attr")).isEqualTo("ASKIP");
        assertThat(f.get("TRTYPE.color")).isEqualTo("BLUE");
        assertThat(f.get("TRDESC")).isEqualTo(x("A", 50));
        assertThat(f.get("TRDESC.attr")).isEqualTo("ASKIP");
        assertThat(f.get("TRDESC.color")).isEqualTo("BLUE");
        assertThat(f.get("CURSOR")).isEqualTo("TRTSEL1");
    }

    @Test
    @DisplayName("BR-COTRTLIC-035 info line centring: (45 - length) / 2 + 1")
    void infoCentring() {
        assertThat(Cotrtlic.centre(x(Cotrtlic.INFO_REC_ACTIONS, 45))).startsWith("  Type").hasSize(45);
        assertThat(Cotrtlic.centre(x(Cotrtlic.INFO_DELETE, 45))).isEqualTo(Cotrtlic.INFO_DELETE);
        assertThat(Cotrtlic.centre(x(Cotrtlic.INFO_UPDATE, 45))).startsWith("  Update").endsWith("save  ");
        assertThat(Cotrtlic.centre(x(Cotrtlic.INFO_DELETE_SUCCESS, 45))).isEqualTo(Cotrtlic.INFO_DELETE_SUCCESS);
        assertThat(Cotrtlic.centre(x(Cotrtlic.INFO_UPDATE_SUCCESS, 45)).indexOf('H')).isEqualTo(9);
    }

    @Test
    @DisplayName("BR-COTRTLIC-036 Db2 message: action, SQLCODE as ----9, detail, cut to 75")
    void db2MessageFormat() {
        assertThat(CobolText.dispSqlcode(100)).isEqualTo("  100");
        assertThat(CobolText.dispSqlcode(-911)).isEqualTo(" -911");
        assertThat(CobolText.dispSqlcode(-532)).isEqualTo(" -532");
        assertThat(CobolText.dispSqlcode(0)).isEqualTo("    0");

        CotrtlicDsntiac verbose = new CotrtlicDsntiac() {
            @Override
            public Result format(int sqlcode, int messageAreaLength) {
                return new Result(0, "DSNT408I SQLCODE = -904, ERROR:  UNSUCCESSFUL EXECUTION CAUSED BY AN UNAVAILABLE RESOURCE");
            }
        };
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo, verbose);
        t.start();
        t.press(Aid.ENTER, "TRTSEL1", "D");
        repo.deleteSqlcode = -904;
        String msg = t.press(Aid.PF10).fields().get("ERRMSG");
        String full = "Delete failed with message: SQLCODE: -904 DSNT408I SQLCODE = -904, ERROR:  UNSUCCESSFUL";
        assertThat(msg).isEqualTo(full.substring(0, 75) + "   ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-041 a selection typed with a filter change is not discarded and arms F10 silently")
    void selectionWithFilterChange() {
        InMemoryCotrtlicRepository repo = InMemoryCotrtlicRepository.seeded();
        Terminal t = new Terminal(repo);
        t.start();
        Map<String, String> f = t.press(Aid.ENTER, "TRTYPE", "01", "TRTSEL1", "D").fields();
        assertRows(f, "01");
        assertThat(f.get("INFOMSG")).isEqualTo(x("", 45));
        assertThat(t.state().deleteFlag).isEqualTo("Y");

        t.press(Aid.PF10);
        assertThat(repo.types).doesNotContainKey("01");
    }
}
