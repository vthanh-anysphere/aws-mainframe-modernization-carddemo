package com.example.carddemo.poc.typelist.application;

import static com.example.carddemo.poc.typelist.application.Terminal.low;
import static com.example.carddemo.poc.typelist.application.Terminal.pad;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import com.example.carddemo.poc.typelist.adapter.memory.InMemoryTransactionTypeList;
import com.example.carddemo.poc.typelist.adapter.record.TypeListCommarea;
import com.example.carddemo.poc.typelist.domain.AttentionKey;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.FieldAttribute;
import com.example.carddemo.poc.typelist.domain.FieldColor;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.ListScreenInput;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.ScreenRowOutput;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import com.example.carddemo.shared.domain.TransactionType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * One CTLI conversation per test against the DB2LTTYP.ctl rows. Information texts are the WS-INFO-MSG 88-levels
 * (COTRTLIC.cbl:237-248), error texts the WS-RETURN-MSG 88-levels (COTRTLIC.cbl:250-262) or the literals moved at
 * COTRTLIC.cbl:1116, 1264, 1534, 1539, 1864-1883 and 1919-1929.
 */
class ListTransactionTypesTest {

    /** WS-INFORM-REC-ACTIONS (COTRTLIC.cbl:239-240), 40 characters centred in 45: two spaces before. */
    private static final String REC_ACTIONS = pad("  Type U to update, D to delete any record", 45);
    /** WS-INFORM-DELETE, 45 characters: no centring room. */
    private static final String DELETE_PROMPT = "Delete HIGHLIGHTED row ? Press F10 to confirm";
    /** WS-INFORM-UPDATE, 41 characters: two spaces before. */
    private static final String UPDATE_PROMPT = pad("  Update HIGHLIGHTED row. Press F10 to save", 45);
    private static final String DELETE_SUCCESS = "HIGHLIGHTED row deleted.Hit Enter to continue";
    /** WS-INFORM-UPDATE-SUCCESS, 27 characters: nine spaces before. */
    private static final String UPDATE_SUCCESS = pad("         HIGHLIGHTED row was updated", 45);
    private static final String DARK = pad("", 45);
    private static final List<String> FIRST_PAGE = List.of("01", "02", "03", "04", "05", "06", "07");

    private static Terminal seeded() {
        return new Terminal(new InMemoryTransactionTypeList(Terminal.SEEDED, Terminal.CODES_WITH_CATEGORIES));
    }

    private static Terminal sixteenRows() {
        return new Terminal(new InMemoryTransactionTypeList(Terminal.withSynthetic(16), Terminal.CODES_WITH_CATEGORIES));
    }

    private static String error(String text) {
        return pad(text, 78);
    }

    @Test
    @DisplayName("BR-COTRTLIC-001 BR-COTRTLIC-040 BR-COTRTLIC-041 BR-COTRTLIC-043 first display from the admin menu")
    void firstDisplayFromAdminMenu() {
        Terminal t = seeded();
        assertThat(t.fromAdminMenu()).isInstanceOf(TypeListReply.SendMap.class);
        // DB2LTTYP.ctl:17-23
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().rows().get(0).description().value()).isEqualTo(pad("PURCHASE", 50));
        assertThat(t.screen().title01()).isEqualTo("      AWS Mainframe Modernization       ");
        assertThat(t.screen().title02()).isEqualTo("              CardDemo                  ");
        assertThat(t.screen().tranName()).isEqualTo("CTLI");
        assertThat(t.screen().programName()).isEqualTo("COTRTLIC");
        assertThat(t.screen().currentDate()).isEqualTo("12/18/26");
        assertThat(t.screen().currentTime()).isEqualTo("09:05:07");
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
        assertThat(t.info()).isEqualTo(REC_ACTIONS);
        assertThat(t.screen().infoMessage().color()).isEqualTo(FieldColor.DFHNEUTR);
        assertThat(t.error()).isEqualTo(error(""));
        // COTRTLIC.cbl:1440-1444: the first display leaves the filters as SEND MAP's LOW-VALUES, cursor on the type filter
        assertThat(t.screen().typeFilter().value()).isEqualTo(low(2));
        assertThat(t.screen().typeFilter().attribute()).isEqualTo(FieldAttribute.UNCHANGED);
        assertThat(t.screen().typeFilter().cursor()).isTrue();
        // seven rows and a +100 look-ahead: no next page, the last key stays the 7th code
        ListState state = t.state();
        assertThat(state.nextPage()).isEqualTo(Indicator.NO);
        assertThat(state.firstTrCode()).isEqualTo("01");
        assertThat(state.lastTrCode()).isEqualTo("07");
        assertThat(state.lastPageDisplayed()).isEqualTo(ListState.LAST_PAGE_NOT_SHOWN);
        SessionArea session = t.session();
        assertThat(session.fromTranid()).isEqualTo("CTLI");
        assertThat(session.fromProgram()).isEqualTo("COTRTLIC");
        assertThat(session.lastMap()).isEqualTo("CTRTLIA");
        assertThat(session.lastMapset()).isEqualTo("COTRTLI");
        assertThat(session.userType()).isEqualTo("A");
        assertThat(session.isPgmEnter()).isTrue();
        byte[] commarea = t.commarea();
        assertThat(commarea).hasSize(2000);
        for (int i = 587; i < 2000; i++) {
            assertThat(commarea[i]).isEqualTo((byte) ' ');
        }
    }

    @Test
    @DisplayName("BR-COTRTLIC-001 no COMMAREA: a new administrator session at page 1, input not received")
    void startWithoutCommarea() {
        Terminal t = seeded();
        t.startWithoutCommarea();
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.session().userType()).isEqualTo("A");
        assertThat(t.session().fromProgram()).isEqualTo("COTRTLIC");
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
        assertThat(t.screen().typeFilter().attribute()).isEqualTo(FieldAttribute.UNCHANGED);
    }

    @Test
    @DisplayName("BR-COTRTLIC-014 BR-COTRTLIC-041 Enter re-reads the page from its first code; blank filters are editable")
    void enterRefreshes() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.info()).isEqualTo(REC_ACTIONS);
        assertThat(t.screen().typeFilter().attribute()).isEqualTo(FieldAttribute.DFHBMFSE);
        assertThat(t.screen().descFilter().attribute()).isEqualTo(FieldAttribute.DFHBMFSE);
        assertThat(t.screen().typeFilter().cursor()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-004 keys other than Enter, PF2, PF3, PF7, PF8 and a pending PF10 are Enter; PF13-24 are PF1-12")
    void otherKeysAreEnter() {
        Terminal t = seeded();
        t.fromAdminMenu();
        for (AttentionKey key : List.of(AttentionKey.DFHPF5, AttentionKey.DFHCLEAR, AttentionKey.DFHPA1, AttentionKey.DFHPF10,
                AttentionKey.DFHPF13)) {
            assertThat(t.press(key)).isInstanceOf(TypeListReply.SendMap.class);
            assertThat(t.codes()).isEqualTo(FIRST_PAGE);
            assertThat(t.error()).isEqualTo(error(""));
        }
        assertThat(t.press(AttentionKey.DFHPF15)).isInstanceOf(TypeListReply.Transfer.class);
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 PF3 from the list goes to the admin menu CA00/COADM01C with the session only")
    void pf3ToAdminMenu() {
        Terminal t = seeded();
        t.fromAdminMenu();
        TypeListReply.Transfer xctl = (TypeListReply.Transfer) t.press(AttentionKey.DFHPF3);
        assertThat(xctl.handoff().program()).isEqualTo("COADM01C");
        SessionArea s = xctl.handoff().commarea();
        assertThat(s.toTranid()).isEqualTo("CA00");
        assertThat(s.toProgram()).isEqualTo("COADM01C");
        assertThat(s.fromTranid()).isEqualTo("CTLI");
        assertThat(s.fromProgram()).isEqualTo("COTRTLIC");
        assertThat(s.userType()).isEqualTo("A");
        assertThat(s.isPgmEnter()).isTrue();
        assertThat(s.lastMapset()).isEqualTo("COTRTLI");
        assertThat(s.lastMap()).isEqualTo("CTRTLIA");
        assertThat(s.area().toBytes()).hasSize(160);
    }

    @Test
    @DisplayName("BR-COTRTLIC-005 PF3 on re-entry returns to the recorded caller")
    void pf3ToRecordedCaller() {
        Terminal t = seeded();
        SessionArea caller = reenter(blankSession().withFromTranid("CM00").withFromProgram("COMEN01C"));
        TypeListReply.Transfer xctl = (TypeListReply.Transfer) t.task(caller.area().toBytes(), AttentionKey.DFHPF3,
                ListScreenInput.lowValues());
        assertThat(xctl.handoff().program()).isEqualTo("COMEN01C");
        assertThat(xctl.handoff().commarea().toTranid()).isEqualTo("CM00");
    }

    @Test
    @DisplayName("BR-COTRTLIC-002 PF3 back from CTTU restarts the list from the top as Enter")
    void pf3FromAddScreenRestarts() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        SessionArea fromUpdate = t.session().withFromTranid("CTTU").withFromProgram("COTRTUPC");
        byte[] area = TypeListCommarea.encode(fromUpdate, t.state());
        assertThat(t.task(area, AttentionKey.DFHPF3, ListScreenInput.lowValues())).isInstanceOf(TypeListReply.SendMap.class);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-003 re-entry from another program clears the session and shows page 1")
    void reentryFromOtherProgram() {
        Terminal t = sixteenRows();
        SessionArea caller = reenter(new SessionArea(blankSession().withFromTranid("CM00").withFromProgram("COMEN01C")
                .withUserType("U").area().withText("CDEMO-USER-ID", "TESTUSER")));
        t.task(caller.area().toBytes(), AttentionKey.DFHENTER, ListScreenInput.lowValues());
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.session().userType()).isEqualTo("A");
        assertThat(t.session().isPgmEnter()).isTrue();
        assertThat(t.session().area().text("CDEMO-USER-ID")).isEqualTo(pad("", 8));
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-006 PF2 transfers to COTRTUPC as a user-type session")
    void pf2ToAddScreen() {
        Terminal t = seeded();
        t.fromAdminMenu();
        TypeListReply.Transfer xctl = (TypeListReply.Transfer) t.press(AttentionKey.DFHPF2);
        assertThat(xctl.handoff().program()).isEqualTo("COTRTUPC");
        SessionArea s = xctl.handoff().commarea();
        assertThat(s.toProgram()).isEqualTo("COTRTUPC");
        assertThat(s.userType()).isEqualTo("U");
        assertThat(s.fromTranid()).isEqualTo("CTLI");
        assertThat(s.isPgmEnter()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-008 BR-COTRTLIC-009 BR-COTRTLIC-015 BR-COTRTLIC-020 page down to the end")
    void pageDown() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        assertThat(t.state().nextPage()).isEqualTo(Indicator.YES);
        assertThat(t.state().lastTrCode()).isEqualTo("08");
        t.press(AttentionKey.DFHPF8);
        assertThat(t.codes()).containsExactly("08", "09", "10", "11", "12", "13", "14");
        assertThat(t.screen().pageNumber()).isEqualTo("2  ");
        assertThat(t.info()).isEqualTo(REC_ACTIONS);
        t.press(AttentionKey.DFHPF8);
        assertThat(t.codes()).containsExactly("15", "16", low(2), low(2), low(2), low(2), low(2));
        assertThat(t.screen().pageNumber()).isEqualTo("3  ");
        assertThat(t.error()).isEqualTo(error("No more pages for these search conditions"));
        assertThat(t.info()).isEqualTo(REC_ACTIONS);
        assertThat(t.state().lastPageDisplayed()).isEqualTo(ListState.LAST_PAGE_SHOWN);
        assertThat(t.state().lastTrCode()).isEqualTo("  ");
        t.press(AttentionKey.DFHPF8);
        assertThat(t.codes()).startsWith("15", "16");
        assertThat(t.error()).isEqualTo(error("No more pages to display"));
        assertThat(t.info()).isEqualTo(DARK);
        assertThat(t.screen().infoMessage().color()).isEqualTo(FieldColor.DFHBMDAR);
        t.press(AttentionKey.DFHENTER);
        assertThat(t.state().lastPageDisplayed()).isEqualTo(ListState.LAST_PAGE_NOT_SHOWN);
    }

    @Test
    @DisplayName("BR-COTRTLIC-017 BR-COTRTLIC-019 page up; arriving on or staying on page 1 says no previous pages")
    void pageUp() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHPF7);
        assertThat(t.codes()).containsExactly("08", "09", "10", "11", "12", "13", "14");
        assertThat(t.screen().pageNumber()).isEqualTo("2  ");
        assertThat(t.state().lastTrCode()).isEqualTo("15");
        assertThat(t.state().nextPage()).isEqualTo(Indicator.YES);
        t.press(AttentionKey.DFHPF7);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
        // COTRTLIC.cbl:1532-1535 runs at display time, after the read, so reaching page 1 also shows it
        assertThat(t.error()).isEqualTo(error("No previous pages to display"));
        assertThat(t.info()).isEqualTo(DARK);
        t.press(AttentionKey.DFHPF7);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.error()).isEqualTo(error("No previous pages to display"));
    }

    @Test
    @DisplayName("BR-COTRTLIC-016 page 9 + 1 is stored as 0 and the next read shows it as page 1")
    void pageNumberWraps() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        ListState onNine = t.state().withScreenNum(9);
        t.task(TypeListCommarea.encode(t.session(), onNine), AttentionKey.DFHPF8, ListScreenInput.lowValues());
        assertThat(t.codes()).startsWith("08");
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-018 fewer than 7 earlier rows on page up is a Db2 error; rows read so far fill the bottom")
    void pageUpPastTheStart() {
        InMemoryTransactionTypeList table = new InMemoryTransactionTypeList(Terminal.withSynthetic(16), List.of());
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHPF8);
        for (String code : List.of("03", "04", "05", "06", "07", "08", "09", "10")) {
            table.executeDelete(code);
        }
        t.press(AttentionKey.DFHPF7);
        assertThat(t.codes()).containsExactly(low(2), "01", "02", "11", "12", "13", "14");
        assertThat(t.error()).isEqualTo(error("Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100 "));
        assertThat(t.state().firstTrCode()).isEqualTo("15");
        assertThat(t.screen().pageNumber()).isEqualTo("2  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-012 BR-COTRTLIC-038 BR-COTRTLIC-042 a non-numeric type filter")
    void invalidTypeFilter() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHENTER, "AB", null);
        assertThat(t.error()).isEqualTo(error("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER"));
        assertThat(t.screen().typeFilter().value()).isEqualTo("AB");
        assertThat(t.screen().typeFilter().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.screen().typeFilter().cursor()).isTrue();
        assertThat(t.codes()).containsExactly("08", "09", "10", "11", "12", "13", "14");
        for (ScreenRowOutput row : t.screen().rows()) {
            assertThat(row.select().attribute()).isEqualTo(FieldAttribute.DFHBMPRO);
            assertThat(row.description().attribute()).isEqualTo(FieldAttribute.DFHBMPRF);
        }
        assertThat(t.state().typeFilter()).isEqualTo("AB");
        assertThat(t.screen().pageNumber()).isEqualTo("0  ");
        assertThat(t.info()).isEqualTo(DARK);
    }

    @Test
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-012 BR-COTRTLIC-042 a valid type filter shows that code only")
    void typeFilter() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHENTER, "03", null);
        assertThat(t.codes()).containsExactly("03", low(2), low(2), low(2), low(2), low(2), low(2));
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
        assertThat(t.screen().typeFilter().value()).isEqualTo("03");
        assertThat(t.screen().rows().get(0).select().attribute()).isEqualTo(FieldAttribute.DFHBMFSE);
        assertThat(t.screen().rows().get(1).select().attribute()).isEqualTo(FieldAttribute.DFHBMPRO);
        t.press(AttentionKey.DFHENTER, "00", null);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().typeFilter().value()).isEqualTo(low(2));
    }

    @Test
    @DisplayName("BR-COTRTLIC-011 BR-COTRTLIC-012 the description filter is a trimmed 'contains' match and restarts paging")
    void descriptionFilter() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHPF8);
        t.press(AttentionKey.DFHENTER, null, "  MENT ");
        // DB2LTTYP.ctl:18 PAYMENT, :23 ADJUSTMENT
        assertThat(t.codes()).containsExactly("02", "07", low(2), low(2), low(2), low(2), low(2));
        assertThat(t.state().descFilter()).isEqualTo(pad("  MENT ", 50));
        assertThat(t.screen().pageNumber()).isEqualTo("1  ");
    }

    @Test
    @DisplayName("BR-COTRTLIC-013 BR-COTRTLIC-038 filters that match nothing are rejected without reading")
    void filtersWithoutRows() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, "99", "ZZZ");
        assertThat(t.error()).isEqualTo(error("No Records found for these filter conditions"));
        assertThat(t.screen().typeFilter().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.screen().descFilter().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().rows().get(0).select().attribute()).isEqualTo(FieldAttribute.DFHBMPRO);
    }

    @Test
    @DisplayName("BR-COTRTLIC-021 an empty table shows 'No records found' and no information line")
    void emptyTable() {
        Terminal t = new Terminal(new InMemoryTransactionTypeList(List.of(), List.of()));
        t.fromAdminMenu();
        assertThat(t.error()).isEqualTo(error("No records found for this search condition."));
        assertThat(t.info()).isEqualTo(DARK);
        assertThat(t.codes()).containsOnly(low(2));
    }

    @Test
    @DisplayName("BR-COTRTLIC-022 BR-COTRTLIC-038 an unknown or lower-case action code is an error on its row")
    void invalidActionCode() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.select(AttentionKey.DFHENTER, Map.of(2, "d"));
        assertThat(t.error()).isEqualTo(error("Action code selected is invalid"));
        ScreenRowOutput row2 = t.screen().rows().get(1);
        assertThat(row2.select().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(row2.select().cursor()).isTrue();
        assertThat(row2.select().value()).isEqualTo("d");
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
        assertThat(t.screen().typeFilter().attribute()).isEqualTo(FieldAttribute.DFHBMASF);
        assertThat(t.screen().typeFilter().color()).isEqualTo(FieldColor.DFHBLUE);
    }

    @Test
    @DisplayName("BR-COTRTLIC-023 more than one action: every D/U row in red, nothing changes")
    void moreThanOneAction() {
        InMemoryTransactionTypeList table = spy(new InMemoryTransactionTypeList(Terminal.SEEDED, Terminal.CODES_WITH_CATEGORIES));
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.select(AttentionKey.DFHENTER, Map.of(2, "D", 5, "U"));
        assertThat(t.error()).isEqualTo(error("Please select only 1 action"));
        assertThat(t.screen().rows().get(1).select().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.screen().rows().get(4).select().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.state().rowSelected()).isEqualTo(2);
        assertThat(t.state().deleteFlag()).isEqualTo(Indicator.UNSET);
        verify(table, never()).executeDelete(any());
        verify(table, never()).executeUpdate(any());
    }

    @Test
    @DisplayName("BR-COTRTLIC-027 BR-COTRTLIC-028 D then PF10: -532 when categories exist (DB2LTCAT.ctl:21)")
    void deleteRestricted() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.select(AttentionKey.DFHENTER, Map.of(3, "D"));
        assertThat(t.info()).isEqualTo(DELETE_PROMPT);
        ScreenRowOutput row3 = t.screen().rows().get(2);
        assertThat(row3.code().color()).isEqualTo(FieldColor.DFHNEUTR);
        assertThat(row3.description().color()).isEqualTo(FieldColor.DFHNEUTR);
        assertThat(row3.select().cursor()).isTrue();
        assertThat(t.state().deleteFlag()).isEqualTo(Indicator.YES);
        t.press(AttentionKey.DFHPF10);
        // COTRTLIC.cbl:1914-1925 and CSDB2RPY.cpy:74-84
        assertThat(t.error()).isEqualTo(error("Please delete associated child records first: SQLCODE: -532 "));
        assertThat(t.state().deleteFlag()).isEqualTo(Indicator.YES);
        assertThat(t.codes()).isEqualTo(FIRST_PAGE);
    }

    @Test
    @DisplayName("BR-COTRTLIC-028 BR-COTRTLIC-029 a successful delete clears the whole session for the next task")
    void deleteSucceeds() {
        InMemoryTransactionTypeList table = new InMemoryTransactionTypeList(Terminal.withSynthetic(8), Terminal.CODES_WITH_CATEGORIES);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, "08", null);
        t.select(AttentionKey.DFHENTER, Map.of(1, "D"));
        t.press(AttentionKey.DFHPF10);
        assertThat(t.info()).isEqualTo(DELETE_SUCCESS);
        assertThat(t.screen().rows().get(0).select().value()).isEqualTo(" ");
        assertThat(t.codes().get(0)).isEqualTo("08");
        assertThat(table.countMatching(new CursorFilter(true, "08", false, pad("", 52))).count()).isZero();
        assertThat(t.state()).isEqualTo(ListState.initialized().atFirstPage());
        SessionArea s = t.session();
        assertThat(s.userType()).isEqualTo(" ");
        assertThat(s.fromProgram()).isEqualTo("COTRTLIC");
        assertThat(s.lastMap()).isEqualTo("CTRTLIA");
        assertThat(s.isPgmEnter()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTLIC-026 U pending, then D on the same row with PF10 deletes without a delete prompt")
    void updateSwitchedToDelete() {
        InMemoryTransactionTypeList table = new InMemoryTransactionTypeList(Terminal.withSynthetic(8), Terminal.CODES_WITH_CATEGORIES);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, "08", null);
        t.select(AttentionKey.DFHENTER, Map.of(1, "U"));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
        t.select(AttentionKey.DFHPF10, Map.of(1, "D"));
        assertThat(t.info()).isEqualTo(DELETE_SUCCESS);
    }

    @Test
    @DisplayName("BR-COTRTLIC-025 PF10 after a filter change is Enter: no database change")
    void pf10NeedsUnchangedScreen() {
        InMemoryTransactionTypeList table = spy(new InMemoryTransactionTypeList(Terminal.SEEDED, Terminal.CODES_WITH_CATEGORIES));
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, null, Map.of(2, "U"), Map.of(2, "PAYMENTS"));
        t.press(AttentionKey.DFHPF10, "02", null);
        verify(table, never()).executeUpdate(any());
        assertThat(t.info()).isEqualTo(DARK);
    }

    @Test
    @DisplayName("BR-COTRTLIC-024 a D entered with a new filter applies to the same row of the new list, prompt suppressed")
    void selectionKeptAcrossFilterChange() {
        Terminal t = sixteenRows();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, "SYNTHETIC", Map.of(1, "D"), Map.of());
        assertThat(t.codes().get(0)).isEqualTo("08");
        assertThat(t.screen().rows().get(0).code().color()).isEqualTo(FieldColor.DFHNEUTR);
        assertThat(t.state().deleteFlag()).isEqualTo(Indicator.YES);
        assertThat(t.info()).isEqualTo(DARK);
    }

    @Test
    @DisplayName("BR-COTRTLIC-030 BR-COTRTLIC-032 BR-COTRTLIC-033 BR-COTRTLIC-034 U, then a case-only change saved with PF10")
    void updateCaseOnly() {
        InMemoryTransactionTypeList table = new InMemoryTransactionTypeList(Terminal.SEEDED, Terminal.CODES_WITH_CATEGORIES);
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.select(AttentionKey.DFHENTER, Map.of(2, "U"));
        assertThat(t.info()).isEqualTo(UPDATE_PROMPT);
        assertThat(t.error()).isEqualTo(error("No change detected with respect to database values."));
        ScreenRowOutput row2 = t.screen().rows().get(1);
        assertThat(row2.code().color()).isEqualTo(FieldColor.DFHNEUTR);
        assertThat(row2.description().attribute()).isEqualTo(FieldAttribute.DFHBMFSE);
        assertThat(row2.description().cursor()).isTrue();
        assertThat(row2.description().color()).isEqualTo(FieldColor.UNCHANGED);
        assertThat(t.screen().rows().get(0).description().attribute()).isEqualTo(FieldAttribute.DFHBMPRF);
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
        // app/data/ASCII/trantype.txt:2 spells the type 'Payment'
        t.press(AttentionKey.DFHPF10, null, null, Map.of(), Map.of(2, "  Payment"));
        assertThat(t.info()).isEqualTo(UPDATE_SUCCESS);
        assertThat(t.error()).isEqualTo(error("No change detected with respect to database values."));
        assertThat(t.screen().rows().get(1).select().value()).isEqualTo(" ");
        assertThat(t.screen().rows().get(1).description().value()).isEqualTo(pad("Payment", 50));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.NO);
        TransactionType stored = table.readForward("02", new CursorFilter(false, "00", false, pad("", 52)), 1).rows().get(0);
        assertThat(stored.description()).hasSize(50).isEqualTo(pad("Payment", 50));
    }

    @Test
    @DisplayName("BR-COTRTLIC-031 BR-COTRTLIC-038 the edited description must be letters, digits and spaces, and not empty")
    void descriptionEdits() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, null, Map.of(2, "U"), Map.of(2, "PAY-MENT"));
        assertThat(t.error()).isEqualTo(error("Transaction Desc can have numbers or alphabets only."));
        assertThat(t.screen().rows().get(1).description().color()).isEqualTo(FieldColor.DFHRED);
        assertThat(t.screen().rows().get(1).description().value()).isEqualTo(pad("PAY-MENT", 50));
        t.press(AttentionKey.DFHENTER, null, null, Map.of(2, "U"), Map.of(2, "*"));
        assertThat(t.error()).isEqualTo(error("Transaction Desc must be supplied."));
        assertThat(t.screen().rows().get(1).description().value()).isEqualTo(pad("*", 50));
    }

    @Test
    @DisplayName("BR-COTRTLIC-035 the type filter message overwrites an invalid action message")
    void lastOverwritingMessageWins() {
        Terminal t = seeded();
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, "AB", null, Map.of(1, "X"), Map.of());
        assertThat(t.error()).isEqualTo(error("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER"));
    }

    @Test
    @DisplayName("BR-COTRTLIC-033 update outcomes +100 and -911 (COTRTLIC.cbl:1861, 1870) keep the update pending")
    void updateFailures() {
        InMemoryTransactionTypeList table = spy(new InMemoryTransactionTypeList(Terminal.SEEDED, Terminal.CODES_WITH_CATEGORIES));
        Terminal t = new Terminal(table);
        t.fromAdminMenu();
        t.press(AttentionKey.DFHENTER, null, null, Map.of(2, "U"), Map.of(2, "PAYMENTS"));
        doReturn(SqlOutcome.notFound()).when(table).executeUpdate(any());
        t.press(AttentionKey.DFHPF10);
        assertThat(t.error()).isEqualTo(error("Record not found. Deleted by others ? SQLCODE:  100 "));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
        doReturn(SqlOutcome.of(SqlOutcome.DEADLOCK)).when(table).executeUpdate(any());
        t.press(AttentionKey.DFHPF10);
        assertThat(t.error()).isEqualTo(error("Deadlock. Someone else updating ? SQLCODE: -911 "));
        assertThat(t.state().updateFlag()).isEqualTo(Indicator.YES);
        assertThat(t.screen().typeFilter().cursor()).isFalse();
    }

    private static SessionArea blankSession() {
        return new SessionArea(CopybookLayouts.CARDDEMO_COMMAREA.blank()).withUserType("A");
    }

    /** CDEMO-PGM-REENTER VALUE 1 (COCOM01Y.cpy). */
    private static SessionArea reenter(SessionArea session) {
        return new SessionArea(session.area().withNumber(SessionArea.PGM_CONTEXT, BigDecimal.ONE));
    }
}
