package com.carddemo.modernization.transactiontypelist.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.shared.domain.CardDemoCommarea;
import com.carddemo.modernization.shared.domain.ScreenText;
import com.carddemo.modernization.transactiontypelist.domain.TypeListAttribute;
import com.carddemo.modernization.transactiontypelist.domain.TypeListColor;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFlag;
import com.carddemo.modernization.transactiontypelist.domain.TypeListKey;
import com.carddemo.modernization.transactiontypelist.domain.TypeListLiterals;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMapInput;
import com.carddemo.modernization.transactiontypelist.domain.TypeListRow;
import com.carddemo.modernization.transactiontypelist.domain.TypeListScreen;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import com.carddemo.modernization.transactiontypelist.domain.TypeListText;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TypeListInteractionTest {

    private static TypeListTerminal terminal(int codes) {
        return new TypeListTerminal(TypeListFakeStore.ofCodes(codes));
    }

    @Nested
    @DisplayName("BR-COTRTLIC-001 session start and re-entry")
    class SessionStart {

        @Test
        @DisplayName("BR-COTRTLIC-001 a direct start (EIBCALEN = 0) shows page 1 from the lowest code")
        void directStart() {
            TypeListTerminal t = terminal(10);
            TypeListReply reply = t.start();
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_MAP);
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.code(7)).isEqualTo("07");
            assertThat(reply.commarea().orElseThrow().userType()).isEqualTo(CardDemoCommarea.USER_TYPE_ADMIN);
            assertThat(t.store.log).containsExactly("probe", "openForward   ", "close");
        }

        @Test
        @DisplayName("BR-COTRTLIC-001 entry from the menu forgets the passed program area and starts on page 1")
        void fromMenu() {
            TypeListTerminal t = terminal(10);
            t.fromMenu();
            assertThat(t.screen().pageno()).isEqualTo("1  ");
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.screen().trtype().value()).isEqualTo(TypeListText.lowValues(2));
        }

        @Test
        @DisplayName("BR-COTRTLIC-001 PF3 coming back from the add screen (CTTU) restarts the list as Enter")
        void backFromAddScreen() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.press(TypeListKey.PF8);
            CardDemoCommarea fromAdd = t.last.commarea().orElseThrow().withNavigation("CTTU", "COTRTUPC", "CTLI", "COTRTLIC")
                    .withPgmContext(CardDemoCommarea.PGM_REENTER);
            TypeListReply reply = t.program.handle(TypeListRequest.returned(TypeListKey.PF3, fromAdd, t.last.programArea().orElseThrow(),
                    TypeListMapInput.empty(), TypeListTerminal.NOW));
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_MAP);
            assertThat(reply.screen().orElseThrow().row(1).trttyp().value()).isEqualTo("01");
            assertThat(reply.programArea().orElseThrow().screenNum()).isEqualTo(1);
        }

        @Test
        @DisplayName("BR-COTRTLIC-001 re-entry from another program with PGM-REENTER resets both areas and shows page 1")
        void reentryFromOtherProgram() {
            TypeListTerminal t = terminal(10);
            CardDemoCommarea other = CardDemoCommarea.initial().withNavigation("CA00", "COADM01C", "CTLI", "COTRTLIC")
                    .withUserType(CardDemoCommarea.USER_TYPE_USER).withPgmContext(CardDemoCommarea.PGM_REENTER);
            TypeListCommarea stale = TypeListCommarea.firstPage().withFirstTrCode("05").withScreenNum(4);
            TypeListReply reply = t.program.handle(TypeListRequest.returned(TypeListKey.ENTER, other, stale, TypeListMapInput.empty(),
                    TypeListTerminal.NOW));
            assertThat(reply.screen().orElseThrow().row(1).trttyp().value()).isEqualTo("01");
            assertThat(reply.programArea().orElseThrow().screenNum()).isEqualTo(1);
            assertThat(reply.commarea().orElseThrow().userType()).isEqualTo(CardDemoCommarea.USER_TYPE_ADMIN);
        }

        @Test
        @DisplayName("BR-COTRTLIC-001 a caller passing only the common area gets an initialised program area (OQ-6-5-TypeList)")
        void onlyCommonArea() {
            TypeListTerminal t = terminal(3);
            CardDemoCommarea other = CardDemoCommarea.initial().withNavigation("CA00", "COADM01C", "CTLI", "COTRTLIC")
                    .withPgmContext(CardDemoCommarea.PGM_REENTER);
            TypeListReply reply = t.program.handle(TypeListRequest.transferIn(TypeListKey.ENTER, other, TypeListTerminal.NOW));
            assertThat(reply.programArea().orElseThrow().row(3).code()).isEqualTo("03");
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-002 accepted keys")
    class Keys {

        @Test
        @DisplayName("BR-COTRTLIC-002 PF5, CLEAR and PA1 act as Enter: the page is redisplayed")
        void otherKeysAreEnter() {
            for (TypeListKey key : new TypeListKey[] {TypeListKey.PF5, TypeListKey.CLEAR, TypeListKey.PA1, TypeListKey.PF13}) {
                TypeListTerminal t = terminal(10);
                t.start();
                TypeListReply reply = t.press(key);
                assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_MAP);
                assertThat(t.code(1)).isEqualTo("01");
                assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_REC_ACTIONS);
            }
        }

        @Test
        @DisplayName("BR-COTRTLIC-002 BR-COTRTLIC-018 PF10 with nothing pending acts as Enter")
        void pf10WithoutPendingAction() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.press(TypeListKey.PF10);
            assertThat(t.store.log).doesNotContain("syncpoint");
            assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_REC_ACTIONS);
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-003 BR-COTRTLIC-004 BR-COTRTLIC-031 navigation")
    class Navigation {

        @Test
        @DisplayName("BR-COTRTLIC-003 BR-COTRTLIC-031 PF3 commits and transfers to COADM01C (CA00) with the common area only")
        void pf3ToAdminMenu() {
            TypeListTerminal t = terminal(10);
            t.start();
            TypeListReply reply = t.press(TypeListKey.PF3);
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.TRANSFER);
            assertThat(reply.program()).isEqualTo("COADM01C");
            CardDemoCommarea ca = reply.commarea().orElseThrow();
            assertThat(ca.toProgram()).isEqualTo("COADM01C");
            assertThat(ca.toTranid()).isEqualTo("CA00");
            assertThat(ca.fromTranid()).isEqualTo("CTLI");
            assertThat(ca.fromProgram()).isEqualTo("COTRTLIC");
            assertThat(ca.userType()).isEqualTo(CardDemoCommarea.USER_TYPE_ADMIN);
            assertThat(ca.pgmContext()).isEqualTo(CardDemoCommarea.PGM_ENTER);
            assertThat(ca.lastMap()).isEqualTo("CTRTLIA");
            assertThat(ca.lastMapset()).isEqualTo("COTRTLI");
            assertThat(reply.programArea()).isEmpty();
            assertThat(t.store.syncpoints).isEqualTo(1);
        }

        @Test
        @DisplayName("BR-COTRTLIC-003 PF3 as the first key from another caller returns to that caller")
        void pf3ToCaller() {
            TypeListTerminal t = terminal(10);
            CardDemoCommarea caller = CardDemoCommarea.initial().withNavigation("CM00", "COMEN01C", "CTLI", "COTRTLIC")
                    .withPgmContext(CardDemoCommarea.PGM_REENTER);
            TypeListReply reply = t.program.handle(TypeListRequest.transferIn(TypeListKey.PF3, caller, TypeListTerminal.NOW));
            assertThat(reply.program()).isEqualTo("COMEN01C");
            assertThat(reply.commarea().orElseThrow().toTranid()).isEqualTo("CM00");
        }

        @Test
        @DisplayName("BR-COTRTLIC-004 BR-COTRTLIC-031 PF2 transfers to COTRTUPC as user type U without a syncpoint")
        void pf2ToAddScreen() {
            TypeListTerminal t = terminal(10);
            t.start();
            TypeListReply reply = t.press(TypeListKey.PF2);
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.TRANSFER);
            assertThat(reply.program()).isEqualTo("COTRTUPC");
            CardDemoCommarea ca = reply.commarea().orElseThrow();
            assertThat(ca.toProgram()).isEqualTo("COTRTUPC");
            assertThat(ca.userType()).isEqualTo(CardDemoCommarea.USER_TYPE_USER);
            assertThat(ca.pgmContext()).isEqualTo(CardDemoCommarea.PGM_ENTER);
            assertThat(t.store.syncpoints).isZero();
        }

        @Test
        @DisplayName("BR-COTRTLIC-004 PF2 is ignored unless this program sent the screen")
        void pf2FromElsewhere() {
            TypeListTerminal t = terminal(10);
            CardDemoCommarea caller = CardDemoCommarea.initial().withNavigation("CA00", "COADM01C", "CTLI", "COTRTLIC")
                    .withPgmContext(CardDemoCommarea.PGM_REENTER);
            TypeListReply reply = t.program.handle(TypeListRequest.transferIn(TypeListKey.PF2, caller, TypeListTerminal.NOW));
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_MAP);
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-005..009 filters")
    class Filters {

        @Test
        @DisplayName("BR-COTRTLIC-005 BR-COTRTLIC-028 a non-numeric type filter is red, takes the cursor and protects the rows")
        void typeFilterNotNumeric() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.typeFilter("AB").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER");
            assertThat(t.screen().trtype().color()).isEqualTo(TypeListColor.RED);
            assertThat(t.screen().cursorField()).isEqualTo("TRTYPE");
            assertThat(t.screen().row(1).trtsel().attribute()).isEqualTo(TypeListAttribute.PROTECTED);
            assertThat(t.store.log).doesNotContain("count");
            assertThat(t.infoLine()).isEmpty();
        }

        @Test
        @DisplayName("BR-COTRTLIC-005 BR-COTRTLIC-007 a two-digit type filter shows only that code")
        void typeFilterSelectsOneCode() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.typeFilter("05").press(TypeListKey.ENTER);
            assertThat(t.code(1)).isEqualTo("05");
            assertThat(t.screen().row(2).trttyp().value()).isEqualTo(TypeListText.lowValues(2));
            assertThat(t.screen().trtype().value()).isEqualTo("05");
        }

        @Test
        @DisplayName("BR-COTRTLIC-005 type filter 00 means no filter")
        void typeFilterZeroIsBlank() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.typeFilter("00").press(TypeListKey.ENTER);
            assertThat(t.code(7)).isEqualTo("07");
            assertThat(t.store.log).doesNotContain("count");
        }

        @Test
        @DisplayName("BR-COTRTLIC-006 the description filter is a contains match, case sensitive")
        void descriptionContains() {
            TypeListTerminal t = terminal(12);
            t.start();
            t.descFilter("ype 1").press(TypeListKey.ENTER);
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.code(2)).isEqualTo("10");
            assertThat(t.code(3)).isEqualTo("11");
            assertThat(t.code(4)).isEqualTo("12");
            t.descFilter("TYPE").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo(TypeListLiterals.NO_RECORDS_FOR_FILTERS);
        }

        @Test
        @DisplayName("BR-COTRTLIC-007 rows are listed in code order from the page's first key")
        void codeOrder() {
            TypeListFakeStore store = new TypeListFakeStore().with("30", "c").with("05", "a").with("12", "b");
            TypeListTerminal t = new TypeListTerminal(store);
            t.start();
            assertThat(t.code(1)).isEqualTo("05");
            assertThat(t.code(2)).isEqualTo("12");
            assertThat(t.code(3)).isEqualTo("30");
        }

        @Test
        @DisplayName("BR-COTRTLIC-008 BR-COTRTLIC-028 a filter matching no rows is rejected, red and the rows protected")
        void filterMatchesNothing() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.typeFilter("55").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("No Records found for these filter conditions");
            assertThat(t.screen().trtype().color()).isEqualTo(TypeListColor.RED);
            assertThat(t.screen().row(1).trtsel().attribute()).isEqualTo(TypeListAttribute.PROTECTED);
            assertThat(t.code(1)).isEqualTo("01");
        }

        @Test
        @DisplayName("BR-COTRTLIC-008 a failed count is reported as 'no records' because its message is overwritten")
        void countFailureOverwritten() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.store.countStatus = new TypeListSqlStatus(-904, "resource unavailable");
            t.typeFilter("05").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("No Records found for these filter conditions");
        }

        @Test
        @DisplayName("BR-COTRTLIC-009 a filter change restarts at page 1 but keeps the row selection and its pending delete")
        void filterChangeKeepsSelection() {
            TypeListTerminal t = terminal(20);
            t.start();
            t.press(TypeListKey.PF8);
            t.select(1, "D").descFilter("Type").press(TypeListKey.ENTER);
            assertThat(t.screen().pageno()).isEqualTo("1  ");
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.screen().row(1).trtsel().value()).isEqualTo("D");
            assertThat(t.infoLine()).isEmpty();
            assertThat(t.last.programArea().orElseThrow().deleteFlag()).isEqualTo(TypeListFlag.YES);
            t.press(TypeListKey.PF10);
            assertThat(t.store.committed).doesNotContainKey("01");
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-011 BR-COTRTLIC-030 BR-COTRTLIC-033 row actions")
    class RowActions {

        @Test
        @DisplayName("BR-COTRTLIC-010 two action codes: 'Please select only 1 action', both rows red")
        void twoActions() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(2, "D").select(5, "U").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("Please select only 1 action");
            assertThat(t.screen().row(2).trtsel().color()).isEqualTo(TypeListColor.RED);
            assertThat(t.screen().row(5).trtsel().color()).isEqualTo(TypeListColor.RED);
            assertThat(t.screen().cursorField()).isEqualTo("TRTSEL2");
        }

        @Test
        @DisplayName("BR-COTRTLIC-010 BR-COTRTLIC-030 only D and U are action codes; lower case d is invalid")
        void invalidActionCode() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "d").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("Action code selected is invalid");
            assertThat(t.screen().row(3).trtsel().color()).isEqualTo(TypeListColor.RED);
        }

        @Test
        @DisplayName("BR-COTRTLIC-011 an unchanged description on a U row reports 'No change detected with respect to database values.'")
        void updateWithoutChange() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "U").description(3, "TYPE 3").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("No change detected with respect to database values.");
        }

        @Test
        @DisplayName("BR-COTRTLIC-011 BR-COTRTLIC-033 a description with other than letters, digits and spaces is rejected")
        void updateWithBadCharacters() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "U").description(3, "Bad-text!").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("Transaction Desc can have numbers or alphabets only.");
            assertThat(t.screen().row(3).trtypd().color()).isEqualTo(TypeListColor.RED);
            assertThat(t.description(3)).isEqualTo("Bad-text!");
        }

        @Test
        @DisplayName("BR-COTRTLIC-011 a blanked description must be supplied and shows as '*'")
        void updateWithBlankDescription() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "U").description(3, "").press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEqualTo("Transaction Desc must be supplied.");
            assertThat(t.description(3)).isEqualTo("*");
        }

        @Test
        @DisplayName("BR-COTRTLIC-033 a 50-character description of letters and digits is accepted")
        void fullLengthDescription() {
            TypeListTerminal t = terminal(10);
            t.start();
            String text = "A".repeat(25) + " " + "9".repeat(24);
            t.select(3, "U").description(3, text).press(TypeListKey.ENTER);
            assertThat(t.errorLine()).isEmpty();
            assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_UPDATE);
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-012..014 delete")
    class Delete {

        private TypeListTerminal requested() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(2, "D").press(TypeListKey.ENTER);
            return t;
        }

        @Test
        @DisplayName("BR-COTRTLIC-012 BR-COTRTLIC-028 Enter with D highlights the row and asks for PF10")
        void deleteRequest() {
            TypeListTerminal t = requested();
            assertThat(t.infoLine()).isEqualTo("Delete HIGHLIGHTED row ? Press F10 to confirm");
            assertThat(t.screen().row(2).trttyp().color()).isEqualTo(TypeListColor.NEUTRAL);
            assertThat(t.screen().row(2).trtypd().color()).isEqualTo(TypeListColor.NEUTRAL);
            assertThat(t.screen().cursorField()).isEqualTo("TRTSEL2");
            assertThat(t.screen().trtype().attribute()).isEqualTo(TypeListAttribute.AUTOSKIP_MDT);
            assertThat(t.screen().trtype().color()).isEqualTo(TypeListColor.BLUE);
            assertThat(t.last.programArea().orElseThrow().deleteFlag()).isEqualTo(TypeListFlag.YES);
            assertThat(t.store.committed).containsKey("02");
        }

        @Test
        @DisplayName("BR-COTRTLIC-013 PF10 deletes, commits, keeps the old rows on screen and resets the whole COMMAREA")
        void deleteConfirmed() {
            TypeListTerminal t = requested();
            TypeListReply reply = t.press(TypeListKey.PF10);
            assertThat(t.store.committed).doesNotContainKey("02");
            assertThat(t.store.syncpoints).isEqualTo(1);
            assertThat(t.infoLine()).isEqualTo("HIGHLIGHTED row deleted.Hit Enter to continue");
            assertThat(t.code(2)).isEqualTo("02");
            assertThat(t.screen().row(2).trtsel().value()).isEqualTo(" ");
            assertThat(reply.programArea().orElseThrow()).isEqualTo(TypeListCommarea.firstPage());
            CardDemoCommarea ca = reply.commarea().orElseThrow();
            assertThat(ca.userType()).isEqualTo(" ");
            assertThat(ca.fromProgram()).isEqualTo("COTRTLIC");
            t.press(TypeListKey.ENTER);
            assertThat(t.code(2)).isEqualTo("03");
        }

        @Test
        @DisplayName("BR-COTRTLIC-014 SQLCODE -532 asks to delete the child rows first and keeps the delete pending")
        void deleteBlockedByChildren() {
            TypeListTerminal t = requested();
            t.store.deleteStatus = new TypeListSqlStatus(-532, "child rows");
            t.press(TypeListKey.PF10);
            assertThat(t.errorLine()).isEqualTo("Please delete associated child records first: SQLCODE: -532 child rows");
            assertThat(t.last.programArea().orElseThrow().deleteFlag()).isEqualTo(TypeListFlag.YES);
            assertThat(t.store.syncpoints).isZero();
        }

        @Test
        @DisplayName("BR-COTRTLIC-014 any other failure, +100 included, is 'Delete failed with message:'")
        void deleteFailed() {
            TypeListTerminal t = requested();
            t.store.pending.remove("02");
            t.press(TypeListKey.PF10);
            assertThat(t.errorLine()).isEqualTo("Delete failed with message: SQLCODE:  100");
            TypeListTerminal u = requested();
            u.store.deleteStatus = new TypeListSqlStatus(-904, "unavailable");
            u.press(TypeListKey.PF10);
            assertThat(u.errorLine()).isEqualTo("Delete failed with message: SQLCODE: -904 unavailable");
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-015..018 update")
    class Update {

        private TypeListTerminal requested(String text) {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "U").description(3, text).press(TypeListKey.ENTER);
            return t;
        }

        @Test
        @DisplayName("BR-COTRTLIC-015 BR-COTRTLIC-028 Enter with U opens the description with the edited text and asks for PF10")
        void updateRequest() {
            TypeListTerminal t = requested("New text");
            assertThat(t.infoLine()).isEqualTo("Update HIGHLIGHTED row. Press F10 to save");
            TypeListScreen.Row row = t.screen().row(3);
            assertThat(row.trtypd().attribute()).isEqualTo(TypeListAttribute.UNPROTECTED_MDT);
            assertThat(row.trttyp().color()).isEqualTo(TypeListColor.NEUTRAL);
            assertThat(t.description(3)).isEqualTo("New text");
            assertThat(t.screen().cursorField()).isEqualTo("TRTYPD3");
            assertThat(t.last.programArea().orElseThrow().updateFlag()).isEqualTo(TypeListFlag.YES);
        }

        @Test
        @DisplayName("BR-COTRTLIC-016 PF10 stores the trimmed text padded to 50, commits and re-reads the page")
        void updateConfirmed() {
            TypeListTerminal t = requested("  New text");
            t.press(TypeListKey.PF10);
            assertThat(t.store.committed.get("03")).isEqualTo(TypeListText.pad("New text", TypeListRow.DESCRIPTION_LENGTH));
            assertThat(t.store.syncpoints).isEqualTo(1);
            assertThat(t.infoLine()).isEqualTo("HIGHLIGHTED row was updated");
            assertThat(t.description(3)).isEqualTo("New text");
            assertThat(t.screen().row(3).trtsel().value()).isEqualTo(" ");
            assertThat(t.screen().cursorField()).isEqualTo("TRTSEL3");
        }

        @Test
        @DisplayName("BR-COTRTLIC-017 +100 reports 'Record not found. Deleted by others ?' and keeps the update pending")
        void updateNotFound() {
            TypeListTerminal t = requested("New text");
            t.store.pending.remove("03");
            t.press(TypeListKey.PF10);
            assertThat(t.errorLine()).isEqualTo("Record not found. Deleted by others ? SQLCODE:  100");
            assertThat(t.last.programArea().orElseThrow().updateFlag()).isEqualTo(TypeListFlag.YES);
        }

        @Test
        @DisplayName("BR-COTRTLIC-017 -911 reports the deadlock and is an input error; other negatives 'Update failed with'")
        void updateFailures() {
            TypeListTerminal t = requested("New text");
            t.store.updateStatus = new TypeListSqlStatus(-911, "deadlock");
            t.press(TypeListKey.PF10);
            assertThat(t.errorLine()).isEqualTo("Deadlock. Someone else updating ? SQLCODE: -911 deadlock");
            TypeListTerminal u = requested("New text");
            u.store.updateStatus = new TypeListSqlStatus(-904, "unavailable");
            u.press(TypeListKey.PF10);
            assertThat(u.errorLine()).isEqualTo("Update failed with SQLCODE: -904 unavailable");
            assertThat(u.store.syncpoints).isZero();
        }

        @Test
        @DisplayName("BR-COTRTLIC-017 a positive SQLCODE other than +100 matches no WHEN: no message, no commit")
        void updatePositiveWarning() {
            TypeListTerminal t = requested("New text");
            t.store.updateStatus = new TypeListSqlStatus(12, "warning");
            t.press(TypeListKey.PF10);
            assertThat(t.errorLine()).isEmpty();
            assertThat(t.store.syncpoints).isZero();
        }

        @Test
        @DisplayName("BR-COTRTLIC-018 a pending delete lets PF10 save an update on the same row without its own prompt")
        void pendingFlagBypassesConfirmation() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "D").press(TypeListKey.ENTER);
            t.select(3, "U").description(3, "Sneaky").press(TypeListKey.PF10);
            assertThat(t.store.committed.get("03")).startsWith("Sneaky");
            assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_UPDATE_SUCCESS);
        }

        @Test
        @DisplayName("BR-COTRTLIC-018 PF10 after selecting another row is treated as Enter")
        void selectionChangeNeedsNewPrompt() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.select(3, "D").press(TypeListKey.ENTER);
            t.select(3, " ").select(4, "D").press(TypeListKey.PF10);
            assertThat(t.store.committed).containsKeys("03", "04");
            assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_DELETE);
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-019..022 paging")
    class Paging {

        @Test
        @DisplayName("BR-COTRTLIC-019 PF8 shows the next page; at the end 'No more pages for these search conditions'")
        void pageDown() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.press(TypeListKey.PF8);
            assertThat(t.screen().pageno()).isEqualTo("2  ");
            assertThat(t.code(1)).isEqualTo("08");
            assertThat(t.code(3)).isEqualTo("10");
            assertThat(t.screen().row(4).trtsel().attribute()).isEqualTo(TypeListAttribute.PROTECTED);
            assertThat(t.errorLine()).isEqualTo("No more pages for these search conditions");
            assertThat(t.infoLine()).isEqualTo(TypeListLiterals.INFORM_REC_ACTIONS);
            t.press(TypeListKey.PF8);
            assertThat(t.errorLine()).isEqualTo("No more pages to display");
            assertThat(t.screen().infomsg().color()).isEqualTo(TypeListColor.DARK_ATTRIBUTE);
            assertThat(t.code(1)).isEqualTo("08");
        }

        @Test
        @DisplayName("BR-COTRTLIC-019 a full last page learns there is no next page from the look-ahead fetch")
        void exactlyOnePage() {
            TypeListTerminal t = terminal(7);
            t.start();
            assertThat(t.last.programArea().orElseThrow().nextPageInd()).isEqualTo(TypeListFlag.LOW_VALUES);
            t.press(TypeListKey.PF8);
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.errorLine()).isEqualTo("No more pages for these search conditions");
        }

        @Test
        @DisplayName("BR-COTRTLIC-020 PF7 goes back a page; on page 1 it says 'No previous pages to display'")
        void pageUp() {
            TypeListTerminal t = terminal(20);
            t.start();
            t.press(TypeListKey.PF8);
            t.press(TypeListKey.PF7);
            assertThat(t.screen().pageno()).isEqualTo("1  ");
            assertThat(t.code(1)).isEqualTo("01");
            assertThat(t.code(7)).isEqualTo("07");
            // 2500-SETUP-MESSAGE tests CA-FIRST-PAGE after the SUBTRACT, so a successful page-up to page 1 already says so
            assertThat(t.errorLine()).isEqualTo("No previous pages to display");
            t.press(TypeListKey.PF7);
            assertThat(t.errorLine()).isEqualTo("No previous pages to display");
            assertThat(t.infoLine()).isEmpty();
            assertThat(t.code(1)).isEqualTo("01");
        }

        @Test
        @DisplayName("BR-COTRTLIC-020 a previous page with fewer than 7 rows is reported as a fetch error")
        void shortPreviousPage() {
            TypeListTerminal t = terminal(20);
            t.start();
            t.press(TypeListKey.PF8);
            t.press(TypeListKey.PF8);
            for (int i = 1; i <= 12; i++) {
                t.store.pending.remove(String.format("%02d", i));
            }
            t.press(TypeListKey.PF7);
            assertThat(t.screen().pageno()).isEqualTo("2  ");
            assertThat(t.errorLine()).isEqualTo("Error on fetch Cursor C-TR-TYPE-BACKWARD SQLCODE:  100");
            assertThat(t.code(7)).isEqualTo("14");
            assertThat(t.code(6)).isEqualTo("13");
            assertThat(t.screen().row(1).trttyp().value()).isEqualTo(TypeListText.lowValues(2));
        }

        @Test
        @DisplayName("BR-COTRTLIC-021 the page number is one digit: after page 9 the next page shows as 1")
        void pageNumberWraps() {
            TypeListTerminal t = terminal(80);
            t.start();
            for (int i = 0; i < 8; i++) {
                t.press(TypeListKey.PF8);
            }
            assertThat(t.screen().pageno()).isEqualTo("9  ");
            t.press(TypeListKey.PF8);
            assertThat(t.code(1)).isEqualTo("64");
            assertThat(t.screen().pageno()).isEqualTo("1  ");
        }

        @Test
        @DisplayName("BR-COTRTLIC-022 every redisplay re-reads the current page from the database")
        void enterRereads() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.store.with("03", "Changed elsewhere");
            t.press(TypeListKey.ENTER);
            assertThat(t.description(3)).isEqualTo("Changed elsewhere");
        }
    }

    @Nested
    @DisplayName("BR-COTRTLIC-023..028 screen, messages and state")
    class ScreenAndState {

        @Test
        @DisplayName("BR-COTRTLIC-023 the header shows CTLI, COTRTLIC, the titles, MM/DD/YY, HH:MM:SS and the page")
        void header() {
            TypeListTerminal t = terminal(3);
            t.start();
            TypeListScreen s = t.screen();
            assertThat(s.trnname()).isEqualTo("CTLI");
            assertThat(s.pgmname()).isEqualTo("COTRTLIC");
            assertThat(s.title01()).isEqualTo(ScreenText.TITLE01);
            assertThat(s.title02()).isEqualTo(ScreenText.TITLE02);
            assertThat(s.curdate()).isEqualTo("12/18/26");
            assertThat(s.curtime()).isEqualTo("14:05:09");
            assertThat(s.pageno()).isEqualTo("1  ");
        }

        @Test
        @DisplayName("BR-COTRTLIC-024 BR-COTRTLIC-034 the information line is centred in 45 and the error line is 78 wide")
        void messageLines() {
            TypeListTerminal t = terminal(3);
            t.start();
            assertThat(t.screen().infomsg().value()).isEqualTo("  Type U to update, D to delete any record   ");
            assertThat(t.screen().infomsg().color()).isEqualTo(TypeListColor.NEUTRAL);
            assertThat(t.screen().errmsg()).hasSize(78).isBlank();
        }

        @Test
        @DisplayName("BR-COTRTLIC-024 an empty table shows 'No records found for this search condition.' and no information")
        void emptyTable() {
            TypeListTerminal t = terminal(0);
            t.start();
            assertThat(t.errorLine()).isEqualTo("No records found for this search condition.");
            assertThat(t.screen().infomsg().color()).isEqualTo(TypeListColor.DARK_ATTRIBUTE);
        }

        @Test
        @DisplayName("BR-COTRTLIC-025 a failed priming query replaces the screen with the long message and ends the conversation")
        void connectivityFailure() {
            TypeListTerminal t = terminal(3);
            t.store.probeStatus = new TypeListSqlStatus(-904, "communication error");
            TypeListReply reply = t.start();
            assertThat(reply.kind()).isEqualTo(TypeListReply.Kind.SEND_TEXT);
            assertThat(reply.text()).hasSize(800).startsWith("Db2 access failure. SQLCODE: -904 communication error");
            assertThat(reply.commarea()).isEmpty();
            assertThat(reply.nextTransid()).isEmpty();
        }

        @Test
        @DisplayName("BR-COTRTLIC-026 list read errors: open, page-row fetch labelled close, and look-ahead fetch")
        void listReadErrors() {
            TypeListTerminal open = terminal(10);
            open.store.openStatus = new TypeListSqlStatus(-204, "undefined name");
            open.start();
            assertThat(open.errorLine()).isEqualTo("C-TR-TYPE-FORWARD Open SQLCODE: -204 undefined name");
            assertThat(open.screen().row(1).trttyp().value()).isEqualTo(TypeListText.lowValues(2));

            TypeListTerminal fetch = terminal(10);
            fetch.store.failFetchAt = 3;
            fetch.store.fetchStatus = new TypeListSqlStatus(-904, "unavailable");
            fetch.start();
            assertThat(fetch.errorLine()).isEqualTo("C-TR-TYPE-FORWARD close SQLCODE: -904 unavailable");
            assertThat(fetch.code(2)).isEqualTo("02");

            TypeListTerminal lookAhead = terminal(10);
            lookAhead.store.failFetchAt = 8;
            lookAhead.store.fetchStatus = new TypeListSqlStatus(-904, "unavailable");
            lookAhead.start();
            assertThat(lookAhead.errorLine()).isEqualTo("C-TR-TYPE-FORWARD fetch SQLCODE: -904 unavailable");
            assertThat(lookAhead.code(7)).isEqualTo("07");
        }

        @Test
        @DisplayName("BR-COTRTLIC-026 a failed cursor close is reported with the close label")
        void closeError() {
            TypeListTerminal t = terminal(3);
            t.store.closeStatus = new TypeListSqlStatus(-501, "cursor not open");
            t.start();
            assertThat(t.errorLine()).isEqualTo("C-TR-TYPE-FORWARD close SQLCODE: -501 cursor not open");
        }

        @Test
        @DisplayName("BR-COTRTLIC-027 BR-COTRTLIC-029 the reply carries the common area and the 7-row program area with TRANSID CTLI")
        void stateCarried() {
            TypeListTerminal t = terminal(10);
            TypeListReply reply = t.start();
            assertThat(reply.nextTransid()).isEqualTo("CTLI");
            CardDemoCommarea ca = reply.commarea().orElseThrow();
            assertThat(ca.fromTranid()).isEqualTo("CTLI");
            assertThat(ca.fromProgram()).isEqualTo("COTRTLIC");
            assertThat(ca.lastMap()).isEqualTo("CTRTLIA");
            assertThat(ca.lastMapset()).isEqualTo("COTRTLI");
            TypeListCommarea area = reply.programArea().orElseThrow();
            assertThat(area.rows()).hasSize(TypeListCommarea.PAGE_SIZE);
            assertThat(area.firstTrCode()).isEqualTo("01");
            assertThat(area.lastTrCode()).isEqualTo("08");
            assertThat(area.nextPageInd()).isEqualTo(TypeListFlag.YES);
            assertThat(area.screenNum()).isEqualTo(1);
            assertThat(area.row(7)).isEqualTo(TypeListRow.fetched("07", "Type 7"));
        }

        @Test
        @DisplayName("BR-COTRTLIC-028 on the first display the filters keep map defaults and the cursor goes to the type filter")
        void firstDisplayCursor() {
            TypeListTerminal t = terminal(3);
            t.start();
            assertThat(t.screen().trtype().attribute()).isEqualTo(TypeListAttribute.MAP_DEFAULT);
            assertThat(t.screen().cursorField()).isEqualTo("TRTYPE");
            assertThat(t.screen().row(1).trtypd().attribute()).isEqualTo(TypeListAttribute.PROTECTED_MDT);
            assertThat(t.screen().row(1).trtsel().attribute()).isEqualTo(TypeListAttribute.UNPROTECTED_MDT);
        }

        @Test
        @DisplayName("BR-COTRTLIC-028 later displays keep valid filter values editable")
        void laterDisplayFilters() {
            TypeListTerminal t = terminal(10);
            t.start();
            t.descFilter("Type").press(TypeListKey.ENTER);
            assertThat(t.screen().trdesc().attribute()).isEqualTo(TypeListAttribute.UNPROTECTED_MDT);
            assertThat(t.screen().trdesc().value()).isEqualTo(TypeListText.pad("Type", 50));
            assertThat(t.screen().trtype().attribute()).isEqualTo(TypeListAttribute.UNPROTECTED_MDT);
        }
    }
}
