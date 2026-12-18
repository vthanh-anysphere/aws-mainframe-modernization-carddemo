package com.carddemo.modernization.transactiontypeupdate.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.shared.domain.AbendData;
import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.shared.domain.ScreenText;
import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateMemoryStore.Statement;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateAttribute;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateColor;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateCommarea;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateField;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateKey;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateMessages;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateScreen;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateSqlResult;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateState;
import com.carddemo.modernization.transactiontypeupdate.domain.TypeUpdateText;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Scripted runs of transaction CTTU through every path of COTRTUPC, against an in-memory TRANSACTION_TYPE whose
 * outcomes are the Db2 SQLCODEs the program tests. Suspected legacy defects are reproduced, not fixed.
 */
class TypeUpdateTransactionTest {

    private static final String LOW2 = TypeUpdateText.lowValues(2);
    private static final String LOW50 = TypeUpdateText.lowValues(50);
    private static final String SEARCH_PROMPT = "Enter transaction type to be maintained";

    private final TypeUpdateMemoryStore store = new TypeUpdateMemoryStore().with("01", "Purchase").with("02", "Payment");
    private final TypeUpdateTerminal terminal = new TypeUpdateTerminal(store);

    /** The information line as an independent oracle: (40 - length) / 2 spaces, then the text, in 45 characters. */
    private static String centred(String text) {
        return TypeUpdateText.fit(" ".repeat((40 - text.length()) / 2) + text, TypeUpdateScreen.INFO_WIDTH);
    }

    private static String errorLine(String text) {
        return TypeUpdateText.fit(text, TypeUpdateScreen.ERROR_WIDTH);
    }

    /** SQLERRML as two characters (high, low byte), then the first {@code keep} characters of SQLERRMC. */
    private static String sqlerrm(String text, int keep) {
        return "\u0000" + (char) text.length() + text.substring(0, keep);
    }

    private TypeUpdateResult.Shown details() {
        terminal.typeTransactionId();
        return terminal.typeCodeShown("01");
    }

    private TypeUpdateResult.Shown validatedChange() {
        details();
        return terminal.typeDescriptionShown("Purchase at shop");
    }

    private TypeUpdateResult.Shown notFound() {
        terminal.typeTransactionId();
        return terminal.typeCodeShown("07");
    }

    private TypeUpdateResult.Shown confirmDelete() {
        details();
        return terminal.pressShown(TypeUpdateKey.PF4);
    }

    private static AbendData abend(TypeUpdateResult r) {
        assertThat(r).isInstanceOf(TypeUpdateResult.Abended.class);
        return ((TypeUpdateResult.Abended) r).abend();
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 BR-COTRTUPC-037 BR-COTRTUPC-038 BR-COTRTUPC-046: typed directly, the blank search screen with the header")
    void typedDirectlyShowsBlankSearchScreen() {
        TypeUpdateResult.Shown s = terminal.typeTransactionId();
        TypeUpdateScreen screen = s.screen();
        assertThat(screen.title01()).isEqualTo(ScreenText.TITLE01).contains("AWS Mainframe Modernization");
        assertThat(screen.title02()).isEqualTo(ScreenText.TITLE02).contains("CardDemo");
        assertThat(screen.tranName()).isEqualTo("CTTU");
        assertThat(screen.programName()).isEqualTo("COTRTUPC");
        assertThat(screen.currentDate()).isEqualTo("03/07/26");
        assertThat(screen.currentTime()).isEqualTo("14:05:09");
        assertThat(screen.typeCode()).isEqualTo(LOW2);
        assertThat(screen.description()).isEqualTo(LOW50);
        assertThat(screen.infoMessage()).isEqualTo(centred(SEARCH_PROMPT));
        assertThat(screen.infoMessageAttribute()).isEqualTo(TypeUpdateAttribute.AUTOSKIP_BRIGHT);
        assertThat(screen.errorMessage()).isEqualTo(errorLine(""));
        assertThat(screen.typeCodeEditable()).isTrue();
        assertThat(screen.descriptionEditable()).isFalse();
        assertThat(screen.cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
        assertThat(screen.showsEnterAndExit()).isTrue();
        assertThat(screen.showsDelete() || screen.showsSave() || screen.showsCancel()).isFalse();
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(s.programArea().changeAction()).isEqualTo('\u0000');
        assertThat(s.commarea().pgmContext()).isEqualTo(CardDemoCommarea.PGM_REENTER);
        assertThat(s.commarea().acctId()).isZero();
        assertThat(store.calls()).isEmpty();
    }

    @Test
    @DisplayName("BR-COTRTUPC-002 BR-COTRTUPC-003 BR-COTRTUPC-041: arriving from the admin menu or the list starts on the blank search screen")
    void arrivalFromMenuOrListStartsFresh() {
        for (String[] caller : List.of(new String[] {"COADM01C", "CA00"}, new String[] {"COTRTLIC", "CTLI"})) {
            TypeUpdateTerminal t = new TypeUpdateTerminal(store);
            TypeUpdateResult.Shown s = t.arriveFrom(caller[0], caller[1]);
            assertThat(s.screen().infoMessage()).isEqualTo(centred(SEARCH_PROMPT));
            assertThat(s.screen().typeCode()).isEqualTo(LOW2);
            // BR-COTRTUPC-003: the 105 bytes past the caller's 160-byte area are modelled as an initialised program area
            assertThat(s.programArea()).isEqualTo(TypeUpdateCommarea.initial().withState(TypeUpdateState.NOT_FETCHED));
            assertThat(s.commarea().fromProgram()).isEqualTo(caller[0]);
            assertThat(s.commarea().pgmContext()).isEqualTo(CardDemoCommarea.PGM_REENTER);
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-001 BR-COTRTUPC-040: the COMMAREA returned with CTTU carries the screen state between key presses")
    void commareaCarriesState() {
        TypeUpdateResult.Shown s = details();
        assertThat(s.programArea().changeAction()).isEqualTo('S');
        assertThat(s.programArea().oldType()).isEqualTo("01");
        assertThat(s.programArea().oldDescription()).isEqualTo(TypeUpdateText.fit("Purchase", 50));
        assertThat(TypeUpdateMessages.THIS_TRANID).isEqualTo("CTTU");
        assertThatThrownBy(() -> new TypeUpdateCommarea('S', "1", "", "", "")).isInstanceOf(IllegalArgumentException.class);
        TypeUpdateCommarea unknown = new TypeUpdateCommarea('Q', "  ", TypeUpdateText.spaces(50), "  ", TypeUpdateText.spaces(50));
        assertThatThrownBy(unknown::state).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("BR-COTRTUPC-004: PF13-PF24 act as PF1-PF12")
    void shiftedKeysActAsUnshifted() {
        details();
        assertThat(terminal.press(TypeUpdateKey.PF16)).isInstanceOf(TypeUpdateResult.Shown.class);
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.CONFIRM_DELETE);
        assertThat(terminal.press(TypeUpdateKey.PF24)).isInstanceOf(TypeUpdateResult.Shown.class);
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        validatedChange();
        terminal.press(TypeUpdateKey.PF17);
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
        assertThat(terminal.press(TypeUpdateKey.PF15)).isInstanceOf(TypeUpdateResult.Transferred.class);
    }

    @Test
    @DisplayName("BR-COTRTUPC-005: a key not accepted in the state shows 'Invalid key pressed' and keeps the state")
    void rejectedKeysKeepState() {
        notFound();
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF4);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Invalid key pressed"));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.DETAILS_NOT_FOUND);
        confirmDelete();
        s = terminal.pressShown(TypeUpdateKey.ENTER);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Invalid key pressed"));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CONFIRM_DELETE);
        terminal.typeTransactionId();
        for (TypeUpdateKey key : List.of(TypeUpdateKey.CLEAR, TypeUpdateKey.PA1, TypeUpdateKey.PF7, TypeUpdateKey.OTHER)) {
            s = terminal.pressShown(key);
            assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Invalid key pressed"));
            assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        }
        assertThat(store.calls()).containsExactly("SELECT 07", "SELECT 01");
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 BR-COTRTUPC-030: function-key hints per screen state")
    void functionKeyHints() {
        TypeUpdateScreen s = details().screen();
        assertThat(List.of(s.showsEnterAndExit(), s.showsDelete(), s.showsSave(), s.showsCancel())).containsExactly(true, true, false, true);
        s = terminal.pressShown(TypeUpdateKey.PF4).screen();
        assertThat(List.of(s.showsEnterAndExit(), s.showsDelete(), s.showsSave(), s.showsCancel())).containsExactly(false, true, false, true);
        s = validatedChange().screen();
        assertThat(List.of(s.showsEnterAndExit(), s.showsDelete(), s.showsSave(), s.showsCancel())).containsExactly(true, false, true, true);
        s = notFound().screen();
        assertThat(List.of(s.showsEnterAndExit(), s.showsDelete(), s.showsSave(), s.showsCancel())).containsExactly(true, false, true, true);
        s = terminal.pressShown(TypeUpdateKey.PF5).screen();
        assertThat(List.of(s.showsEnterAndExit(), s.showsDelete(), s.showsSave(), s.showsCancel())).containsExactly(true, false, false, true);
    }

    @Test
    @DisplayName("BR-COTRTUPC-007 BR-COTRTUPC-040 BR-COTRTUPC-041: F3 commits and transfers to the admin menu when no caller is recorded")
    void exitWithoutCallerGoesToAdminMenu() {
        validatedChange();
        TypeUpdateResult r = terminal.press(TypeUpdateKey.PF3);
        assertThat(r).isInstanceOf(TypeUpdateResult.Transferred.class);
        TypeUpdateResult.Transferred t = (TypeUpdateResult.Transferred) r;
        assertThat(t.program()).isEqualTo("COADM01C");
        CardDemoCommarea c = t.commarea();
        assertThat(c.toProgram()).isEqualTo("COADM01C");
        assertThat(c.toTranid()).isEqualTo("CA00");
        assertThat(c.fromProgram()).isEqualTo("COTRTUPC");
        assertThat(c.fromTranid()).isEqualTo("CTTU");
        assertThat(c.userType()).isEqualTo("A");
        assertThat(c.pgmContext()).isEqualTo(CardDemoCommarea.PGM_ENTER);
        assertThat(c.lastMap()).isEqualTo("CTRTUPA");
        // LIT-THISMAPSET 'COTRTUP ' moved into the 7-byte CDEMO-LAST-MAPSET
        assertThat(c.lastMapset()).isEqualTo("COTRTUP");
        assertThat(store.commits()).isEqualTo(1);
        assertThat(store.rows()).containsEntry("01", "Purchase");
    }

    @Test
    @DisplayName("BR-COTRTUPC-007: F3 returns to the recorded caller and forces the user type to admin (reproduced defect)")
    void exitReturnsToCallerAsAdmin() {
        CardDemoCommarea fromList = CardDemoCommarea.initial().withNavigation("CTLI", "COTRTLIC", "CTTU", "COTRTUPC")
                .withUserType(CardDemoCommarea.USER_TYPE_USER).withPgmContext(CardDemoCommarea.PGM_ENTER);
        TypeUpdateTransaction tx = new TypeUpdateTransaction(store, () -> TypeUpdateTerminal.NOW);
        TypeUpdateResult r = tx.handle(TypeUpdateRequest.transferredFrom(TypeUpdateKey.PF3, fromList));
        TypeUpdateResult.Transferred t = (TypeUpdateResult.Transferred) r;
        assertThat(t.program()).isEqualTo("COTRTLIC");
        assertThat(t.commarea().toTranid()).isEqualTo("CTLI");
        assertThat(t.commarea().userType()).isEqualTo(CardDemoCommarea.USER_TYPE_ADMIN);
    }

    @Test
    @DisplayName("BR-COTRTUPC-008: a finished or cancelled action sends any next key back to the blank search screen")
    void finishedActionsReset() {
        validatedChange();
        terminal.press(TypeUpdateKey.PF5);
        TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) terminal.typeCode(TypeUpdateKey.ENTER, "02");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(s.screen().typeCode()).isEqualTo(LOW2);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(""));
        assertThat(store.calls()).filteredOn(x -> x.startsWith("SELECT")).containsExactly("SELECT 01");

        details();
        s = terminal.pressShown(TypeUpdateKey.PF12);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(s.screen().infoMessage()).isEqualTo(centred(SEARCH_PROMPT));

        notFound();
        assertThat(terminal.pressShown(TypeUpdateKey.PF12).programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        notFound();
        terminal.press(TypeUpdateKey.PF5);
        assertThat(terminal.pressShown(TypeUpdateKey.PF12).programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);

        confirmDelete();
        terminal.press(TypeUpdateKey.PF4);
        // an otherwise invalid key after a finished delete still resets
        s = terminal.pressShown(TypeUpdateKey.PF7);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-009 BR-COTRTUPC-036: code edits on the search screen")
    void codeEdits() {
        terminal.typeTransactionId();
        TypeUpdateResult.Shown s = terminal.typeCodeShown("AB");
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Tran Type code must be numeric."));
        assertThat(s.screen().typeCodeColor()).isEqualTo(TypeUpdateColor.RED);
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
        // BR-COTRTUPC-039: the invalid-search-key state K is overwritten at once
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);

        s = terminal.typeCodeShown("00");
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Tran Type code must not be zero."));

        for (String blank : List.of("  ", "* ")) {
            s = terminal.typeCodeShown(blank);
            assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Tran Type code must be supplied."));
            assertThat(s.screen().typeCode()).isEqualTo("* ");
            assertThat(s.screen().typeCodeColor()).isEqualTo(TypeUpdateColor.RED);
        }
        // BR-COTRTUPC-036: fields the terminal did not send (LOW-VALUES) count as not entered
        s = (TypeUpdateResult.Shown) terminal.press(TypeUpdateKey.ENTER, LOW2, LOW50);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Tran Type code must be supplied."));

        terminal.typeCodeShown(" 2");
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.SHOW_DETAILS);
        assertThat(store.calls()).containsExactly("SELECT 02");
    }

    @Test
    @DisplayName("BR-COTRTUPC-010: the numeric test accepts signs and decimal points; '.5' is looked up as '00' (reproduced defect)")
    void numericTestAcceptsSignsAndPoints() {
        terminal.typeTransactionId();
        terminal.typeCodeShown("-5");
        terminal.press(TypeUpdateKey.PF12);
        terminal.typeCodeShown("+5");
        terminal.press(TypeUpdateKey.PF12);
        terminal.typeCodeShown("5.");
        terminal.press(TypeUpdateKey.PF12);
        terminal.typeCodeShown(".5");
        assertThat(store.calls()).containsExactly("SELECT 05", "SELECT 05", "SELECT 05", "SELECT 00");
        assertThat(terminal.screen().typeCode()).isEqualTo("00");
    }

    @Test
    @DisplayName("BR-COTRTUPC-011 BR-COTRTUPC-012 BR-COTRTUPC-013: a found code shows the details with the search prompt")
    void foundCodeShowsDetails() {
        TypeUpdateResult.Shown s = details();
        assertThat(store.calls()).containsExactly("SELECT 01");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.SHOW_DETAILS);
        assertThat(s.screen().typeCode()).isEqualTo("01");
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase", 50));
        assertThat(s.screen().typeCodeAttribute()).isEqualTo(TypeUpdateAttribute.PROTECTED_FSET);
        assertThat(s.screen().descriptionAttribute()).isEqualTo(TypeUpdateAttribute.UNPROTECTED_FSET);
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
        assertThat(s.programArea().newType()).isEqualTo("  ");
        assertThat(s.programArea().newDescription()).isEqualTo(TypeUpdateText.spaces(50));
        // BR-COTRTUPC-013: the details state shares the search prompt; 'Selected transaction type shown above' never shows
        assertThat(s.screen().infoMessage()).isEqualTo(centred(SEARCH_PROMPT));
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-014 BR-COTRTUPC-046: an unknown code offers an add, the code stays editable and red")
    void unknownCodeOffersAdd() {
        TypeUpdateResult.Shown s = notFound();
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.DETAILS_NOT_FOUND);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("No record found for this key in database"));
        assertThat(s.screen().typeCode()).isEqualTo("07");
        assertThat(s.screen().typeCodeColor()).isEqualTo(TypeUpdateColor.RED);
        assertThat(s.screen().typeCodeEditable()).isTrue();
        assertThat(s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Press F05 to add. F12 to cancel"));
        assertThat(s.programArea().oldType()).isEqualTo("  ");
        assertThat(s.programArea().newType()).isEqualTo("07");
    }

    @Test
    @DisplayName("BR-COTRTUPC-015: a lookup error shows the SQLCODE and 18 characters of the message, then offers an add")
    void lookupErrorOffersAdd() {
        String text = "DBRM OR PACKAGE NAME NOT FOUND IN PLAN";
        store.next(Statement.SELECT, TypeUpdateSqlResult.failed(-805, text));
        terminal.typeTransactionId();
        TypeUpdateResult.Shown s = terminal.typeCodeShown("01");
        String message = "Error accessing: TRANSACTION_TYPE table. SQLCODE: -805:" + sqlerrm(text, 18);
        assertThat(message).hasSize(75);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(message));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.DETAILS_NOT_FOUND);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Press F05 to add. F12 to cancel"));
        assertThat(s.screen().showsSave()).isTrue();
    }

    @Test
    @DisplayName("BR-COTRTUPC-016: a new code on the not-found screen is looked up without the code edits (reproduced defect)")
    void newCodeOnNotFoundBypassesEdits() {
        notFound();
        terminal.typeCodeShown("5");
        terminal.typeCodeShown("AB");
        terminal.typeCodeShown("AB");
        assertThat(store.calls()).containsExactly("SELECT 07", "SELECT 5 ", "SELECT AB", "SELECT AB");
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.DETAILS_NOT_FOUND);
        TypeUpdateResult.Shown s = terminal.typeCodeShown("* ");
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Tran Type code must be supplied."));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-017 BR-COTRTUPC-018: F5 on not-found starts an add with the remembered code; Enter edits only the description")
    void addMode() {
        notFound();
        TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) terminal.typeCode(TypeUpdateKey.PF5, "09");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CREATE_NEW_RECORD);
        assertThat(s.screen().typeCode()).isEqualTo("07");
        assertThat(s.screen().typeCodeEditable()).isFalse();
        assertThat(s.screen().descriptionEditable()).isTrue();
        assertThat(s.screen().description()).isEqualTo(LOW50);
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Enter new transaction type details."));
        assertThat(terminal.pressShown(TypeUpdateKey.PF5).screen().errorMessage()).isEqualTo(errorLine("Invalid key pressed"));

        s = terminal.typeDescriptionShown("Fee-s");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_NOT_OK);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Transaction Desc can have numbers or alphabets only."));
        s = terminal.typeDescriptionShown("Late fees");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
        assertThat(s.programArea().newType()).isEqualTo("07");
        assertThat(store.calls()).containsExactly("SELECT 07");
    }

    @Test
    @DisplayName("BR-COTRTUPC-019: description edits on the details screen")
    void descriptionEdits() {
        details();
        TypeUpdateResult.Shown s = terminal.typeDescriptionShown("   ");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_NOT_OK);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Transaction Desc must be supplied."));
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("*", 50));
        assertThat(s.screen().descriptionColor()).isEqualTo(TypeUpdateColor.RED);
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Update transaction type details shown."));

        s = terminal.typeDescriptionShown("Pay-ment");
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Transaction Desc can have numbers or alphabets only."));
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Pay-ment", 50));
        assertThat(s.screen().descriptionColor()).isEqualTo(TypeUpdateColor.RED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-020: 'no change' ignores letter case and surrounding spaces")
    void noChangeIgnoresCaseAndSpaces() {
        details();
        TypeUpdateResult.Shown s = terminal.typeDescriptionShown("  PURCHASE");
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("No change detected with respect to values fetched."));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.SHOW_DETAILS);
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
    }

    @Test
    @DisplayName("BR-COTRTUPC-021: a validated change waits for F5 with every field protected")
    void validatedChangeWaits() {
        TypeUpdateResult.Shown s = validatedChange();
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase at shop", 50));
        assertThat(s.screen().typeCodeEditable() || s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Changes validated.Press F5 to save"));
        s = terminal.pressShown(TypeUpdateKey.ENTER);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
        assertThat(store.calls()).containsExactly("SELECT 01");
        assertThat(store.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-022 BR-COTRTUPC-024 BR-COTRTUPC-046: F5 saves the description padded to 50 and commits")
    void saveUpdatesAndCommits() {
        validatedChange();
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF5);
        String padded = TypeUpdateText.fit("Purchase at shop", 50);
        assertThat(store.calls()).containsExactly("SELECT 01", "UPDATE 01=" + padded);
        assertThat(store.rows()).containsEntry("01", padded);
        assertThat(store.commits()).isEqualTo(1);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Changes committed to database"));
        assertThat(s.screen().typeCodeEditable() || s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
    }

    @Test
    @DisplayName("BR-COTRTUPC-022: saving an add inserts after the update finds no row")
    void saveOfAddInserts() {
        notFound();
        terminal.press(TypeUpdateKey.PF5);
        terminal.typeDescriptionShown("Late fees");
        terminal.press(TypeUpdateKey.PF5);
        String padded = TypeUpdateText.fit("Late fees", 50);
        assertThat(store.calls()).containsExactly("SELECT 07", "UPDATE 07=" + padded, "INSERT 07=" + padded);
        assertThat(store.rows()).containsEntry("07", padded);
        assertThat(store.commits()).isEqualTo(1);
        assertThat(terminal.area().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
    }

    @Test
    @DisplayName("BR-COTRTUPC-023: no concurrency check, last writer wins and a deleted row is re-created (reproduced defect)")
    void lastWriterWins() {
        notFound();
        terminal.press(TypeUpdateKey.PF5);
        terminal.typeDescriptionShown("Late fees");
        store.with("07", "Added by someone else");
        terminal.press(TypeUpdateKey.PF5);
        assertThat(store.rows()).containsEntry("07", TypeUpdateText.fit("Late fees", 50));
        assertThat(store.calls()).noneMatch(x -> x.startsWith("INSERT"));

        validatedChange();
        store.deletedElsewhere("01");
        terminal.press(TypeUpdateKey.PF5);
        assertThat(store.rows()).containsEntry("01", TypeUpdateText.fit("Purchase at shop", 50));
        assertThat(terminal.screen().errorMessage()).isEqualTo(errorLine(""));
    }

    @Test
    @DisplayName("BR-COTRTUPC-025 BR-COTRTUPC-046: a lock failure on save shows the lock message, commits nothing, and resets next")
    void lockFailureOnSave() {
        validatedChange();
        store.next(Statement.UPDATE, TypeUpdateSqlResult.failed(TypeUpdateSqlResult.LOCK_FAILED, "DEADLOCK OR TIMEOUT"));
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF5);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_LOCK_ERROR);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Could not lock record for update"));
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Changes unsuccessful"));
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase at shop", 50));
        assertThat(s.screen().typeCodeEditable()).isTrue();
        assertThat(s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
        assertThat(store.commits()).isZero();
        s = (TypeUpdateResult.Shown) terminal.typeCode(TypeUpdateKey.ENTER, "02");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(store.calls()).filteredOn(x -> x.startsWith("SELECT")).containsExactly("SELECT 01");
    }

    @Test
    @DisplayName("BR-COTRTUPC-026 BR-COTRTUPC-039: a failed update is reported as committed and state F is never reached (reproduced defect)")
    void failedUpdateReportedAsCommitted() {
        String text = "AN UPDATE, INSERT, OR SET VALUE IS NULL";
        validatedChange();
        store.next(Statement.UPDATE, TypeUpdateSqlResult.failed(-407, text));
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF5);
        String message = "Error updating: TRANSACTION_TYPE Table. SQLCODE: -407:" + sqlerrm(text, 19);
        assertThat(message).hasSize(75);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(message));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Changes committed to database"));
        assertThat(store.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-026 BR-COTRTUPC-027: a failed insert shows the update's SQLCODE 100 and 6 characters of its own message")
    void failedInsertShowsUpdateSqlcode() {
        String text = "null value in column violates not-null constraint";
        notFound();
        terminal.press(TypeUpdateKey.PF5);
        terminal.typeDescriptionShown("Late fees");
        store.next(Statement.INSERT, TypeUpdateSqlResult.unmapped("23502", text));
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF5);
        String message = "Error inserting record into: TRANSACTION_TYPE Table. SQLCODE:  100:" + sqlerrm(text, 6);
        assertThat(message).hasSize(75);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(message));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OKAYED_AND_DONE);
        assertThat(store.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-028 BR-COTRTUPC-029: F12 on a validated change cancels it without reading the table again")
    void cancelValidatedChange() {
        validatedChange();
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF12);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_BACKED_OUT);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Update was cancelled"));
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase", 50));
        assertThat(s.screen().descriptionEditable()).isTrue();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.DESCRIPTION);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Update transaction type details shown."));
        // BR-COTRTUPC-029: the re-read branch never runs
        assertThat(store.calls()).containsExactly("SELECT 01");

        s = terminal.pressShown(TypeUpdateKey.ENTER);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_NOT_OK);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("No change detected with respect to values fetched."));
    }

    @Test
    @DisplayName("BR-COTRTUPC-028 BR-COTRTUPC-046 BR-COTRTUPC-008: F12 on a validated add shows an editable empty code, then resets")
    void cancelValidatedAdd() {
        notFound();
        terminal.press(TypeUpdateKey.PF5);
        terminal.typeDescriptionShown("Late fees");
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF12);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_BACKED_OUT);
        assertThat(s.screen().typeCode()).isEqualTo("  ");
        assertThat(s.screen().typeCodeEditable()).isTrue();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
        assertThat(s.screen().infoMessage()).isEqualTo(centred(SEARCH_PROMPT));
        s = (TypeUpdateResult.Shown) terminal.typeCode(TypeUpdateKey.ENTER, "02");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
        assertThat(store.calls()).containsExactly("SELECT 07");
    }

    @Test
    @DisplayName("BR-COTRTUPC-030: F4 on the details asks for confirmation and discards an edited description")
    void deleteAsksConfirmation() {
        details();
        TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) terminal.typeDescription(TypeUpdateKey.PF4, "Edited");
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CONFIRM_DELETE);
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase", 50));
        assertThat(s.screen().typeCodeEditable() || s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Delete this record ? Press F4 to confirm"));
        assertThat(s.screen().functionKeysAttribute()).isEqualTo(TypeUpdateAttribute.DARK);
    }

    @Test
    @DisplayName("BR-COTRTUPC-031 BR-COTRTUPC-038: F4 again deletes the fetched code, commits and shows the centred success line")
    void deleteConfirmed() {
        confirmDelete();
        TypeUpdateResult.Shown s = (TypeUpdateResult.Shown) terminal.press(TypeUpdateKey.PF4, "02", LOW50);
        assertThat(store.calls()).containsExactly("SELECT 01", "DELETE 01");
        assertThat(store.rows()).doesNotContainKey("01").containsKey("02");
        assertThat(store.commits()).isEqualTo(1);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.DELETE_DONE);
        assertThat(s.screen().infoMessage()).isEqualTo("           Delete successful.                ");
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase", 50));
        assertThat(s.screen().typeCodeEditable() || s.screen().descriptionEditable()).isFalse();
        assertThat(terminal.pressShown(TypeUpdateKey.ENTER).programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-032: a delete refused by category rows shows -532 with 13 characters of the message and stays in state 8")
    void deleteRefusedByChildren() {
        store.referencedByCategories("01");
        confirmDelete();
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF4);
        String text = "update or delete on table violates foreign key";
        String message = "Please delete associated child records first:SQLCODE : -532:" + sqlerrm(text, 13);
        assertThat(message).hasSize(75);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(message));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.START_DELETE);
        assertThat(s.screen().infoMessage()).isEqualTo(centred(SEARCH_PROMPT));
        assertThat(s.screen().showsDelete() || s.screen().showsSave() || s.screen().showsCancel()).isFalse();
        assertThat(s.screen().cursor()).isEqualTo(TypeUpdateField.TYPE_CODE);
        assertThat(s.screen().typeCodeEditable() || s.screen().descriptionEditable()).isFalse();
        assertThat(s.screen().typeCodeColor()).isEqualTo(TypeUpdateColor.MAP_DEFAULT);
        assertThat(store.rows()).containsKey("01");
        assertThat(store.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-033: any other delete result, +100 included, is a failed delete")
    void otherDeleteErrors() {
        confirmDelete();
        store.deletedElsewhere("01");
        TypeUpdateResult.Shown s = terminal.pressShown(TypeUpdateKey.PF4);
        String message = "Delete failed with message:SQLCODE :  100:" + "\u0000\u0000" + " ".repeat(31);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine(message));
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.DELETE_FAILED);
        assertThat(s.screen().infoMessage()).isEqualTo(centred("Changes unsuccessful"));
        assertThat(s.screen().typeCodeColor()).isEqualTo(TypeUpdateColor.RED);
        assertThat(s.screen().description()).isEqualTo(TypeUpdateText.fit("Purchase", 50));

        String text = "UNSUCCESSFUL EXECUTION CAUSED BY AN UNAVAILABLE RESOURCE";
        store.with("01", "Purchase");
        confirmDelete();
        store.next(Statement.DELETE, TypeUpdateSqlResult.failed(-904, text));
        s = terminal.pressShown(TypeUpdateKey.PF4);
        assertThat(s.screen().errorMessage()).isEqualTo(errorLine("Delete failed with message:SQLCODE : -904:" + sqlerrm(text, 31)));
        assertThat(terminal.pressShown(TypeUpdateKey.PF5).programArea().state()).isEqualTo(TypeUpdateState.NOT_FETCHED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-034 BR-COTRTUPC-045: an unexpected state after the edits abends 9999 with UNEXPECTED DATA SCENARIO")
    void unexpectedStateAbends() {
        confirmDelete();
        AbendData a = abend(terminal.press(TypeUpdateKey.PF5));
        assertThat(a.code()).isEqualTo("9999");
        assertThat(a.culprit()).isEqualTo("COTRTUPC");
        assertThat(a.message()).isEqualTo(TypeUpdateText.fit("UNEXPECTED DATA SCENARIO", AbendData.initial().message().length()));

        store.referencedByCategories("01");
        confirmDelete();
        terminal.press(TypeUpdateKey.PF4);
        assertThat(abend(terminal.press(TypeUpdateKey.ENTER)).message()).startsWith("UNEXPECTED DATA SCENARIO");
    }

    @Test
    @DisplayName("BR-COTRTUPC-035 BR-COTRTUPC-045: a store failure abends 9999; ABEND-MSG is spaces, never the LOW-VALUES default")
    void storeFailureAbends() {
        store.next(Statement.SELECT, TypeUpdateSqlResult.unmapped("57014", "canceling statement due to statement timeout"));
        terminal.typeTransactionId();
        AbendData a = abend(terminal.typeCode(TypeUpdateKey.ENTER, "01"));
        assertThat(a.code()).isEqualTo("9999");
        assertThat(a.culprit()).isEqualTo("COTRTUPC");
        assertThat(a.reason()).isEqualTo(AbendData.initial().reason());
        assertThat(a.message()).isBlank().isNotEqualTo(TypeUpdateMessages.UNEXPECTED_ABEND);
        assertThat(store.commits()).isZero();
    }

    @Test
    @DisplayName("BR-COTRTUPC-038: the information and error lines keep their 45 and 78 character fields")
    void messageLineWidths() {
        for (TypeUpdateResult.Shown s : List.of(terminal.typeTransactionId(), terminal.typeCodeShown("AB"), notFound(), confirmDelete())) {
            assertThat(s.screen().infoMessage()).hasSize(TypeUpdateScreen.INFO_WIDTH);
            assertThat(s.screen().errorMessage()).hasSize(TypeUpdateScreen.ERROR_WIDTH);
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-039 BR-COTRTUPC-043: message texts are copied byte for byte, unused ones included")
    void messageTexts() {
        assertThat(TypeUpdateMessages.PROMPT_FOR_CONFIRMATION).startsWith("Changes validated.Press F5 to save").hasSize(40);
        assertThat(TypeUpdateMessages.PROMPT_CREATE_NEW_RECORD).startsWith("Press F05 to add. F12 to cancel");
        assertThat(TypeUpdateMessages.PROMPT_DELETE_CONFIRM).isEqualTo("Delete this record ? Press F4 to confirm");
        assertThat(TypeUpdateMessages.FOUND_TRANTYPE_DATA).startsWith("Selected transaction type shown above");
        assertThat(TypeUpdateMessages.NAME_MUST_BE_ALPHA).startsWith("Name can only contain alphabets and spaces").hasSize(75);
        assertThat(TypeUpdateMessages.INVALID_KEY).startsWith("Invalid Key pressed. ");
        assertThat(TypeUpdateMessages.EXIT_MESSAGE).startsWith("PF03 pressed.Exiting              ");
        assertThat(TypeUpdateMessages.DATA_WAS_CHANGED_BEFORE_UPDATE).startsWith("Record changed by some one else. Please review");
        assertThat(TypeUpdateMessages.NO_SEARCH_CRITERIA_RECEIVED).startsWith("No input received");
        assertThat(TypeUpdateMessages.CODING_TO_BE_DONE).startsWith("Looks Good.... so far");
        assertThat(TypeUpdateState.REVIEW_NEW_RECORD.code()).isEqualTo('V');
    }

    @Test
    @DisplayName("BR-COTRTUPC-042: the screen fields keep their 2 and 50 character widths")
    void fieldWidths() {
        CardDemoCommarea c = CardDemoCommarea.initial();
        assertThatThrownBy(() -> new TypeUpdateRequest(TypeUpdateKey.ENTER, "123", LOW50, Optional.of(c), Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TypeUpdateRequest(TypeUpdateKey.ENTER, LOW2, LOW50 + " ", Optional.of(c), Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        details();
        String fifty = "A".repeat(49) + "9";
        TypeUpdateResult.Shown s = terminal.typeDescriptionShown(fifty);
        assertThat(s.programArea().newDescription()).isEqualTo(fifty);
        assertThat(s.programArea().state()).isEqualTo(TypeUpdateState.CHANGES_OK_NOT_CONFIRMED);
    }

    @Test
    @DisplayName("BR-COTRTUPC-044: the statements address the table by code, and -911 / -532 / +100 are the codes acted on")
    void resultCodes() {
        assertThat(TypeUpdateSqlResult.NOT_FOUND).isEqualTo(100);
        assertThat(TypeUpdateSqlResult.LOCK_FAILED).isEqualTo(-911);
        assertThat(TypeUpdateSqlResult.CHILD_ROWS_EXIST).isEqualTo(-532);
        assertThat(TypeUpdateSqlResult.display(-911)).isEqualTo(" -911");
        assertThat(TypeUpdateSqlResult.display(100)).isEqualTo("  100");
        assertThatThrownBy(() -> TypeUpdateSqlResult.unmapped("40P01", "deadlock detected").code())
                .isInstanceOf(IllegalStateException.class);
    }
}
