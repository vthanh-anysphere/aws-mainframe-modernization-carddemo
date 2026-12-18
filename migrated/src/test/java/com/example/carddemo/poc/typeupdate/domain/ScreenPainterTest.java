package com.example.carddemo.poc.typeupdate.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Attribute;
import com.example.carddemo.poc.typeupdate.domain.ScreenOutput.Cursor;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScreenPainterTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 1, 2, 3, 4, 5);
    private static final CardDemoArea REENTER = CardDemoArea.initialized(CopybookLayouts.CARDDEMO_COMMAREA).withPgmReenter();

    private static ScreenOutput paint(char action, EditFlags flags) {
        // DB2LTTYP.ctl:17
        TypeDetails purchase = TypeDetails.initialized().withType("01").withDescription("PURCHASE");
        ProgramState state = new ProgramState(new ChangeAction(action), purchase, purchase);
        return ScreenPainter.paint(REENTER, state, flags, ReturnMessage.off(), NOW).screen();
    }

    private static ScreenOutput paint(char action) {
        return paint(action, EditFlags.initialized());
    }

    @Test
    @DisplayName("BR-COTRTUPC-043 date mm/dd/yy and time hh:mm:ss with leading zeros")
    void header() {
        ScreenOutput s = paint('S');
        assertThat(s.curdate()).isEqualTo("01/02/27");
        assertThat(s.curtime()).isEqualTo("03:04:05");
    }

    @Test
    @DisplayName("BR-COTRTUPC-039 editable fields per state")
    void protection() {
        assertThat(paint('S').trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(paint('E').trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(paint('R').trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        assertThat(paint('B').trtydsc().attribute()).isEqualTo(Attribute.DFHBMFSE);
        for (char locked : new char[] {'N', 'C', '9', '8', '7', '6'}) {
            assertThat(paint(locked).trtypcd().attribute()).isEqualTo(Attribute.DFHBMPRF);
            assertThat(paint(locked).trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
        }
        for (char search : new char[] {'\0', ' ', 'K', 'X', 'L', 'F', 'V'}) {
            assertThat(paint(search).trtypcd().attribute()).isEqualTo(Attribute.DFHBMFSE);
            assertThat(paint(search).trtydsc().attribute()).isEqualTo(Attribute.DFHBMPRF);
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-040 cursor placement in test order")
    void cursor() {
        assertThat(paint('X').cursor()).isEqualTo(Cursor.TRTYPCD);
        assertThat(paint('C').cursor()).isEqualTo(Cursor.TRTYPCD);
        assertThat(paint('S', EditFlags.initialized().withTranFilter('0')).cursor()).isEqualTo(Cursor.TRTYPCD);
        assertThat(paint('R').cursor()).isEqualTo(Cursor.TRTYDSC);
        assertThat(paint('N').cursor()).isEqualTo(Cursor.TRTYDSC);
        assertThat(paint('L').cursor()).isEqualTo(Cursor.TRTYDSC);
        assertThat(paint('9').cursor()).isEqualTo(Cursor.TRTYPCD);
        assertThat(paint('7').cursor()).isEqualTo(Cursor.TRTYPCD);
    }

    @Test
    @DisplayName("BR-COTRTUPC-041 function-key legend per state; F6=Add never shown")
    void legend() {
        for (char state : new char[] {'\0', 'K', 'X', 'S', 'R', '9', '8', '7', '6', 'E', 'N', 'L', 'F', 'C', 'B'}) {
            ScreenOutput s = paint(state);
            ChangeAction a = new ChangeAction(state);
            assertThat(s.fkeys()).isEqualTo(state == '9' ? Attribute.DFHBMDAR : Attribute.DFHBMASB);
            assertThat(s.fkey04()).isEqualTo(a.showDetails() || a.confirmDelete() ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT);
            assertThat(s.fkey05()).isEqualTo(state == 'N' || state == 'X' ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT);
            assertThat(s.fkey06()).isEqualTo(Attribute.MAP_DEFAULT);
            assertThat(s.fkey12()).isEqualTo("NSX9R".indexOf(state) >= 0 ? Attribute.DFHBMASB : Attribute.MAP_DEFAULT);
        }
    }

    @Test
    @DisplayName("BR-COTRTUPC-042 the information line is centred in 40, rounded down, and bright")
    void infoLine() {
        // COTRTUPC.cbl:1251-1260
        assertThat(InfoMessage.of("Delete successful.").centred()).isEqualTo(" ".repeat(11) + "Delete successful." + " ".repeat(11));
        assertThat(InfoMessage.of("Press F05 to add. F12 to cancel").centred()).isEqualTo(" ".repeat(4) + "Press F05 to add. F12 to cancel" + " ".repeat(5));
        assertThat(InfoMessage.of("Delete this record ? Press F4 to confirm").centred()).isEqualTo("Delete this record ? Press F4 to confirm");
        assertThat(paint('8').infomsg().value()).startsWith("Enter transaction type to be maintained");
        assertThat(paint('8').infomsg().attribute()).isEqualTo(Attribute.DFHBMASB);
        assertThat(paint('8').errmsg()).hasSize(78);
    }

    @Test
    @DisplayName("BR-COTRTUPC-016 BR-COTRTUPC-024 S shows the fetched values; E shows the entered ones")
    void shownValues() {
        TypeDetails fetched = TypeDetails.initialized().withType("01").withDescription("PURCHASE");
        TypeDetails entered = TypeDetails.initialized().withType("01").withDescription("PURCHASES");
        ProgramState state = new ProgramState(ChangeAction.SHOW_DETAILS, fetched, entered);
        ScreenPainter.Painted shown = ScreenPainter.paint(REENTER, state, EditFlags.initialized(), ReturnMessage.off(), NOW);
        assertThat(shown.screen().trtydsc().value()).isEqualTo(fetched.description());
        assertThat(shown.state().newDetails()).isEqualTo(TypeDetails.initialized());
        ScreenPainter.Painted edited = ScreenPainter.paint(REENTER, state.withAction(ChangeAction.CHANGES_NOT_OK),
                EditFlags.initialized().withDescription('0'), ReturnMessage.off(), NOW);
        assertThat(edited.screen().trtydsc().value()).isEqualTo(entered.description());
        assertThat(edited.screen().trtydsc().color()).isEqualTo(ScreenOutput.Color.DFHRED);
    }
}
