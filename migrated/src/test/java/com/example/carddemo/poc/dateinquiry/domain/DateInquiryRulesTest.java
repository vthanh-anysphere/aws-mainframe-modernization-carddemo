package com.example.carddemo.poc.dateinquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Characterisation tests derived from app/app-vsam-mq/cbl/CODATE01.cbl. CICS cannot run here, so there are no golden
 * captures; the only timestamp in the export is the CSD DEFINETIME of CODATE01.
 */
class DateInquiryRulesTest {

    /** DEFINETIME(23/03/23 15:10:46) of DEFINE PROGRAM(CODATE01) (app/app-vsam-mq/csd/CRDDEMOM.csd:14). */
    static final LocalDateTime CSD_DEFINE_TIME = LocalDateTime.of(2023, 3, 23, 15, 10, 46);
    /** TIMESEP without a value (CODATE01.cbl:352): ':' is the assumed default (MIGRATION_NOTES.md open question). */
    static final String ASSUMED_TIMESEP = ":";

    @Test
    @DisplayName("BR-CODATE01-006 'SYSTEM DATE : ' date 'SYSTEM TIME : ' time, no space between, spaces to 1000")
    void replyLayout() {
        String reply = DateReply.of(CSD_DEFINE_TIME, ASSUMED_TIMESEP);
        assertThat(reply).hasSize(1000);
        assertThat(reply.substring(0, 46)).isEqualTo("SYSTEM DATE : 03-23-2023SYSTEM TIME : 15:10:46");
        assertThat(reply.substring(46)).isBlank();
    }

    @Test
    @DisplayName("BR-CODATE01-005 MM-DD-YYYY with DATESEP('-'), leading zeros kept")
    void dateFormat() {
        assertThat(DateReply.mmddyyyy(LocalDate.of(2023, 3, 23))).isEqualTo("03-23-2023");
        assertThat(DateReply.mmddyyyy(LocalDate.of(2024, 1, 5))).isEqualTo("01-05-2024");
    }

    @Test
    @DisplayName("BR-CODATE01-005 the time is hh, mm, ss with the TIMESEP separator, 8 characters")
    void timeFormat() {
        assertThat(DateReply.time(LocalTime.of(15, 10, 46), ASSUMED_TIMESEP)).isEqualTo("15:10:46");
        assertThat(DateReply.time(LocalTime.of(0, 0, 0), ASSUMED_TIMESEP)).isEqualTo("00:00:00");
        assertThat(DateReply.time(LocalTime.of(15, 10, 46), ".")).isEqualTo("15.10.46");
    }

    @Test
    @DisplayName("BR-CODATE01-008 the error record is MQ-ERR-DISPLAY (113 bytes) followed by spaces up to 1000")
    void errorRecordLayout() {
        ErrorDisplay d = ErrorDisplay.initial().withFailure(ErrorDisplay.PUT_FAILED, "CARD.DEMO.REPLY.DATE");
        assertThat(d.text()).hasSize(113);
        assertThat(d.errorRecord()).hasSize(1000).startsWith(d.text());
        assertThat(d.errorRecord().substring(113)).isBlank();
        // Source label blank except for the trigger failure (CODATE01.cbl:149).
        assertThat(d.text().substring(0, 27)).isBlank();
        assertThat(d.text().substring(27, 52)).isEqualTo("MQPUT ERR" + " ".repeat(16));
        assertThat(d.text().substring(65)).isEqualTo("CARD.DEMO.REPLY.DATE" + " ".repeat(28));
    }
}
