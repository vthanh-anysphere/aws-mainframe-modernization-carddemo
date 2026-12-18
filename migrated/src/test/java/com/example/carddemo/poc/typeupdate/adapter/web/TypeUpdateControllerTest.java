package com.example.carddemo.poc.typeupdate.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.typeupdate.adapter.memory.InMemoryTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.adapter.legacy.XctlHandOffFacade;
import com.example.carddemo.poc.typeupdate.application.ScreenRequest;
import com.example.carddemo.poc.typeupdate.domain.AidKey;
import com.example.carddemo.poc.typeupdate.domain.Alphanumeric;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;
import com.example.carddemo.poc.typeupdate.domain.ChangeAction;
import com.example.carddemo.poc.typeupdate.domain.ProgramState;
import com.example.carddemo.poc.typeupdate.domain.TypeDetails;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeUpdateControllerTest {

    private final InMemoryTransactionTypeTable table = InMemoryTransactionTypeTable.seeded();
    private final TypeUpdateController controller = new TypeUpdateController(() -> table, new XctlHandOffFacade(),
            () -> LocalDateTime.of(2026, 12, 18, 9, 5, 7));

    @Test
    @DisplayName("BR-COTRTUPC-002 BR-COTRTUPC-003 BR-COTRTUPC-015 two tasks over HTTP: the COMMAREA carries the state")
    void conversation() {
        TypeUpdateResponse first = controller.task(new TypeUpdateRequest(null, "DFHENTER", null, null));
        assertThat(first.outcome()).isEqualTo("SEND_MAP");
        assertThat(Base64.getDecoder().decode(first.commarea())).hasSize(2000);
        // DB2LTTYP.ctl:23
        TypeUpdateResponse second = controller.task(new TypeUpdateRequest(first.commarea(), "DFHENTER", "7", null));
        assertThat(second.screen().trtydsc().value()).isEqualTo(Alphanumeric.move("ADJUSTMENT", 50));
        assertThat(CommareaCodec.decode(Base64.getDecoder().decode(second.commarea())).orElseThrow().state().action())
                .isEqualTo(ChangeAction.SHOW_DETAILS);
    }

    @Test
    @DisplayName("BR-COTRTUPC-006 BR-COTRTUPC-010 BR-COTRTUPC-027 parity sketch poc-cotrtupc-update replayed")
    void paritySketch() {
        // golden/poc-cotrtupc-update/inputs/request.json: PF5, TRTYPCD '01', TRTYDSC 'PURCHASE', no COMMAREA
        TypeUpdateResponse asWritten = controller.task(new TypeUpdateRequest(null, "DFHPF5", "01", "PURCHASE"));
        assertThat(asWritten.outcome()).isEqualTo("SEND_MAP");
        assertThat(asWritten.screen().trtypcd().value()).isEqualTo(Alphanumeric.lowValues(2));
        assertThat(state(asWritten)).isEqualTo(ChangeAction.DETAILS_NOT_FETCHED);
        // after fetching 01 (DB2LTTYP.ctl:17) the state is S, where F5 is not a valid key (COTRTUPC.cbl:588-593)
        TypeUpdateResponse fetched = controller.task(new TypeUpdateRequest(asWritten.commarea(), "DFHENTER", "01", null));
        TypeUpdateResponse saved = controller.task(new TypeUpdateRequest(fetched.commarea(), "DFHPF5", "01", "PURCHASE"));
        assertThat(state(saved)).isEqualTo(ChangeAction.SHOW_DETAILS);
        // COTRTUPC.cbl:193-194
        assertThat(saved.screen().errmsg().trim()).isEqualTo("Invalid key pressed");
        assertThat(table.syncpoints()).isZero();
    }

    private static ChangeAction state(TypeUpdateResponse response) {
        return CommareaCodec.decode(Base64.getDecoder().decode(response.commarea())).orElseThrow().state().action();
    }

    @Test
    @DisplayName("BR-COTRTUPC-007 F3 answers with the XCTL target and the 160-byte CardDemo area")
    void exit() {
        TypeUpdateResponse first = controller.task(new TypeUpdateRequest(null, "DFHENTER", null, null));
        TypeUpdateResponse exit = controller.task(new TypeUpdateRequest(first.commarea(), "DFHPF3", null, null));
        assertThat(exit.outcome()).isEqualTo("XCTL");
        assertThat(exit.program()).isEqualTo("COADM01C");
        assertThat(Base64.getDecoder().decode(exit.commarea())).hasSize(160);
    }

    @Test
    @DisplayName("BR-COTRTUPC-004 BR-COTRTUPC-005 unknown key names are an untested AID")
    void unknownAid() {
        assertThat(TypeUpdateRequest.aidKey("DFHPF24")).isEqualTo(AidKey.DFHPF24);
        assertThat(TypeUpdateRequest.aidKey("ENTER")).isEqualTo(AidKey.OTHER);
        assertThat(TypeUpdateRequest.aidKey(null)).isEqualTo(AidKey.OTHER);
    }

    @Test
    @DisplayName("BR-COTRTUPC-003 COMMAREA codec: 2000 bytes, LOW-VALUES survive, a short area reads as LOW-VALUES")
    void codec() {
        TypeDetails old = TypeDetails.initialized().withType("01").withDescription("PURCHASE");
        TypeDetails low = new TypeDetails(Alphanumeric.lowValues(2), Alphanumeric.lowValues(50));
        ProgramState state = new ProgramState(ChangeAction.DETAILS_NOT_FETCHED, old, low);
        ScreenRequest.Commarea area = new ScreenRequest.Commarea(
                new CardDemoArea(CommareaCodec.cardDemoLayout().blank()), state);
        byte[] bytes = CommareaCodec.encode(area.cardDemo(), area.state());
        assertThat(bytes).hasSize(CommareaCodec.LENGTH);
        assertThat(CommareaCodec.decode(bytes)).contains(area);
        assertThat(CommareaCodec.decode(new byte[0])).isEmpty();
        byte[] shortArea = Arrays.copyOf(bytes, 160);
        assertThat(CommareaCodec.decode(shortArea).orElseThrow().state())
                .isEqualTo(new ProgramState(ChangeAction.DETAILS_NOT_FETCHED, low, low));
    }

    @Test
    @DisplayName("BR-COTRTUPC-044 an abend answers with ABEND-DATA and code 9999")
    void abend() {
        TypeUpdateResponse r = controller.task(new TypeUpdateRequest(null, "DFHENTER", null, null));
        r = controller.task(new TypeUpdateRequest(r.commarea(), "DFHENTER", "01", null));
        r = controller.task(new TypeUpdateRequest(r.commarea(), "DFHPF4", "01", "PURCHASE"));
        r = controller.task(new TypeUpdateRequest(r.commarea(), "DFHPF5", "01", "PURCHASE"));
        assertThat(r.outcome()).isEqualTo("ABEND");
        assertThat(r.abcode()).isEqualTo("9999");
        assertThat(r.abendData()).startsWith("9999COTRTUPC");
    }
}
