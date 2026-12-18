package com.carddemo.modernization.dateinquiry.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.carddemo.modernization.dateinquiry.adapter.cics.DateInquiryStartTrigger;
import com.carddemo.modernization.dateinquiry.adapter.clock.DateInquirySystemClock;
import com.carddemo.modernization.dateinquiry.adapter.log.DateInquiryLogConsole;
import com.carddemo.modernization.dateinquiry.adapter.mq.DateInquiryInMemoryMq;
import com.carddemo.modernization.dateinquiry.application.DateInquiryEnvelope;
import com.carddemo.modernization.dateinquiry.application.DateInquiryQueueResult;
import com.carddemo.modernization.dateinquiry.application.DateInquiryTriggerData;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DateInquiryAdaptersTest {

    @Test
    @DisplayName("BR-CODATE01-010: the clock adapter reads the configured zone's current time")
    void systemClockReadsTheZone() {
        ZoneId zone = ZoneId.of("UTC");
        LocalDateTime before = ZonedDateTime.now(zone).toLocalDateTime();
        LocalDateTime read = new DateInquirySystemClock(zone).askTime();
        LocalDateTime after = ZonedDateTime.now(zone).toLocalDateTime();
        assertThat(read).isBetween(before, after);
    }

    @Test
    @DisplayName("BR-CODATE01-001 BR-CODATE01-002: the start trigger hands the run its trigger data")
    void startTrigger() {
        assertThat(DateInquiryStartTrigger.forQueue("REQ.Q").retrieve()).isEqualTo(DateInquiryTriggerData.normal("REQ.Q"));
        DateInquiryTriggerData failed = DateInquiryTriggerData.failed(13, 2);
        assertThat(new DateInquiryStartTrigger(failed).retrieve().normal()).isFalse();
    }

    @Test
    @DisplayName("BR-CODATE01-005 BR-CODATE01-015: DISPLAY goes to the log")
    void logConsole() {
        assertThatCode(() -> new DateInquiryLogConsole().show("ERR MQOPEN ERR")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("BR-CODATE01-006 BR-CODATE01-012 BR-CODATE01-014: puts become visible only at commit, with the given ids")
    void inMemoryTransportHoldsPutsUntilCommit() {
        DateInquiryInMemoryMq mq = new DateInquiryInMemoryMq(DateInquiryQueueResult.ok(0, 0), DateInquiryQueueResult.failed(1, 1));
        DateInquiryEnvelope ids = new DateInquiryEnvelope("M", "C", "R");
        mq.sendReply("Q", ids, " ".repeat(1000));
        assertThat(mq.committedOn("Q")).isEmpty();
        mq.commit();
        assertThat(mq.committedOn("Q")).singleElement().satisfies(m -> {
            assertThat(m.envelope()).isEqualTo(ids);
            assertThat(m.payload()).hasSize(1000);
        });
    }
}
