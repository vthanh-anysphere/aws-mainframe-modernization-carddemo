package com.example.carddemo.poc.typeupdate.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeUpdateValuesTest {

    @Test
    @DisplayName("BR-COTRTUPC-001 code X(2) and description X(50), kept for the fetched and the entered values")
    void details() {
        assertThatThrownBy(() -> new TypeDetails("1", Alphanumeric.spaces(50))).isInstanceOf(IllegalArgumentException.class);
        assertThat(TypeDetails.initialized().withType("01").withDescription("PURCHASE").description()).hasSize(50);
        assertThat(ProgramState.LENGTH).isEqualTo(105);
    }

    @Test
    @DisplayName("BR-COTRTUPC-003 screen states: blank and LOW-VALUES both mean 'no details fetched'")
    void states() {
        assertThat(ChangeAction.DETAILS_NOT_FETCHED.detailsNotFetched()).isTrue();
        assertThat(ChangeAction.INITIALIZED.detailsNotFetched()).isTrue();
        assertThat(ChangeAction.CHANGES_OKAYED_LOCK_ERROR.changesMade()).isTrue();
        assertThat(ChangeAction.START_DELETE.deleteInProgress()).isTrue();
        assertThat(ChangeAction.REVIEW_NEW_RECORD.changesMade()).isFalse();
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 PF13-PF24 are stored as PF1-PF12; other keys match nothing")
    void keys() {
        assertThat(AidKey.DFHPF15.stored()).isEqualTo(CcardAid.PFK03);
        assertThat(AidKey.DFHPF24.stored()).isEqualTo(CcardAid.PFK12);
        assertThat(AidKey.DFHPF5.stored()).isEqualTo(CcardAid.PFK05);
        assertThat(AidKey.OTHER.stored()).isEqualTo(CcardAid.NONE);
    }

    @Test
    @DisplayName("BR-COTRTUPC-020 SQLERRM is the binary length followed by the message text; SQLCODE shown as ----9")
    void sqlca() {
        SqlResult r = SqlResult.of(SqlResult.DELETE_RESTRICTED, "TOKEN");
        assertThat(r.sqlerrm()).hasSize(72).startsWith("\0\u0005TOKEN");
        assertThat(r.displayed()).isEqualTo(" -532");
        assertThat(SqlResult.notFound().displayed()).isEqualTo("  100");
        assertThat(SqlResult.of(SqlResult.LOCK_FAILURE, "").displayed()).isEqualTo(" -911");
    }

    @Test
    @DisplayName("BR-COTRTUPC-042 STRING overlays the error line from position 1 and cuts at 75")
    void stringInto() {
        ReturnMessage base = ReturnMessage.of("Update of record failed");
        assertThat(base.string("Error").text()).startsWith("Errore of record failed");
        assertThat(base.string("X".repeat(80)).text()).isEqualTo("X".repeat(75));
    }

    @Test
    @DisplayName("BR-COTRTUPC-044 the abend code 0001 is replaced by 9999; the default text is never used")
    void abend() {
        AbendData data = AbendData.initial().unexpectedDataScenario().abendRoutine();
        assertThat(data.code()).isEqualTo("9999");
        assertThat(data.culprit()).isEqualTo("COTRTUPC");
        assertThat(data.message().trim()).isEqualTo("UNEXPECTED DATA SCENARIO");
        assertThat(AbendData.initial().abendRoutine().message()).isBlank();
        assertThat(data.sent()).hasSize(AbendData.LENGTH);
    }

    @Test
    @DisplayName("BR-COTRTUPC-007 BR-COTRTUPC-008 BR-COTRTUPC-045 CardDemo area moves")
    void cardDemoArea() {
        CardDemoArea area = CardDemoArea.initialized(CopybookLayouts.CARDDEMO_COMMAREA)
                .withText(CardDemoArea.FROM_PROGRAM, "COTRTLIC").withText(CardDemoArea.FROM_TRANID, "CTLI");
        CardDemoArea exit = area.forExit();
        assertThat(exit.toProgram()).isEqualTo("COTRTLIC");
        assertThat(exit.text(CardDemoArea.LAST_MAPSET)).isEqualTo("COTRTUP");
        // app/data/ASCII/acctdata.txt:1, carddata.txt:1
        CardDemoArea withIds = new CardDemoArea(area.withText(CardDemoArea.FROM_TRANID, " ").area()
                .withNumber(CardDemoArea.ACCT_ID, new BigDecimal("00000000001"))
                .withNumber(CardDemoArea.CARD_NUM, new BigDecimal("0500024453765740")));
        assertThat(withIds.withAccountIdCleared().number(CardDemoArea.ACCT_ID)).isZero();
        CardDemoArea housekept = withIds.afterSavedWithoutCaller();
        assertThat(housekept.number(CardDemoArea.CARD_NUM)).isZero();
        assertThat(housekept.text(CardDemoArea.ACCT_STATUS)).isEqualTo("\0");
        assertThat(area.afterSavedWithoutCaller()).isEqualTo(area);
    }
}
