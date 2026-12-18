package com.example.carddemo.poc.typelist.adapter.record;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.ListRow;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.SessionArea;
import com.example.carddemo.shared.adapter.record.CopybookLayouts;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TypeListCommareaTest {

    @Test
    @DisplayName("BR-COTRTLIC-043 2000 bytes: session 1-160, list state 161-587 at the copybook offsets, spaces after")
    void layout() {
        SessionArea session = new SessionArea(CopybookLayouts.CARDDEMO_COMMAREA.blank()).withFromTranid("CTLI").withFromProgram("COTRTLIC");
        // DB2LTTYP.ctl:21 REFUND
        ListState state = ListState.initialized().withTypeFilter("05").withRows(ListState.initialized().rows())
                .withRow(1, new ListRow("05", Alphanumeric.move("REFUND", 50))).withRow(2, ListRow.lowValues())
                .withRowSelected(1).withLastTrCode("05").withFirstTrCode("05").withScreenNum(1)
                .withLastPageDisplayed(ListState.LAST_PAGE_NOT_SHOWN).withNextPage(Indicator.NO).withDeleteFlag(Indicator.YES)
                .withUpdateFlag(Indicator.UNSET);
        byte[] bytes = TypeListCommarea.encode(session, state);
        assertThat(bytes).hasSize(TypeListCommarea.LENGTH);
        String text = new String(bytes, StandardCharsets.US_ASCII);
        assertThat(text.substring(0, 12)).isEqualTo("CTLICOTRTLIC");
        assertThat(text.substring(160, 162)).isEqualTo("05");
        assertThat(text.substring(212, 220)).isEqualTo("05REFUND");
        assertThat(text.substring(264, 316)).isEqualTo(Alphanumeric.lowValues(52));
        assertThat(bytes[576]).isZero();
        assertThat(bytes[577]).isEqualTo((byte) 1);
        assertThat(text.substring(578, 587)).isEqualTo("050519\0Y ");
        assertThat(text.substring(587)).isBlank();
        assertThat(TypeListCommarea.state(bytes)).isEqualTo(state);
        assertThat(TypeListCommarea.session(bytes)).isEqualTo(session);
    }

    @Test
    @DisplayName("BR-COTRTLIC-001 a COMMAREA without the list state restores an initialized one")
    void shortCommarea() {
        byte[] session = CopybookLayouts.CARDDEMO_COMMAREA.blank().toBytes();
        assertThat(TypeListCommarea.state(session)).isEqualTo(ListState.initialized());
        assertThat(TypeListCommarea.session(new byte[0]).area().toBytes()).hasSize(160);
    }
}
