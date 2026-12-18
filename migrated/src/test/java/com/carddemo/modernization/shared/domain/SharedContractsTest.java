package com.carddemo.modernization.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class SharedContractsTest {

    @Test
    void screen_texts_keep_their_picture_widths() {
        assertThat(ScreenText.TITLE01).hasSize(40);
        assertThat(ScreenText.TITLE02).hasSize(40);
        assertThat(ScreenText.THANK_YOU_TITLE).hasSize(40);
        assertThat(ScreenText.MSG_THANK_YOU).hasSize(50);
        assertThat(ScreenText.MSG_INVALID_KEY).hasSize(50);
    }

    @Test
    void initial_commarea_is_spaces_and_zeros() {
        CardDemoCommarea c = CardDemoCommarea.initial();
        assertThat(c.fromProgram()).isBlank().hasSize(8);
        assertThat(c.pgmContext()).isEqualTo(CardDemoCommarea.PGM_ENTER);
        assertThat(c.withUserType(CardDemoCommarea.USER_TYPE_ADMIN).isAdmin()).isTrue();
    }

    @Test
    void date_and_time_use_two_digit_fields() {
        ScreenDateTime d = ScreenDateTime.of(LocalDateTime.of(2026, 1, 5, 7, 8, 9));
        assertThat(d.mmDdYy()).isEqualTo("01/05/26");
        assertThat(d.hhMmSs()).isEqualTo("07:08:09");
    }

    @Test
    void abend_data_starts_as_spaces() {
        assertThat(AbendData.initial().message()).hasSize(72).isBlank();
    }
}
