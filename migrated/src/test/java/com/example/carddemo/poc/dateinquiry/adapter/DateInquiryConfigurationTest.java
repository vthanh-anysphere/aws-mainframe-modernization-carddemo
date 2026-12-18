package com.example.carddemo.poc.dateinquiry.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.dateinquiry.application.ServiceSettings;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class DateInquiryConfigurationTest {

    @Autowired
    private ServiceSettings settings;

    @Test
    @DisplayName("BR-CODATE01-001 BR-CODATE01-009 the configured queues and wait are the legacy literals")
    void legacyValues() {
        // CODATE01.cbl:147 (reply queue), :243 (error queue), :285 (MOVE 5000 TO MQGMO-WAITINTERVAL, milliseconds);
        // TIMESEP has no value at :352, ':' is the assumed default.
        assertThat(settings).isEqualTo(new ServiceSettings("CARD.DEMO.REPLY.DATE", "CARD.DEMO.ERROR", Duration.ofMillis(5000), ":"));
    }
}
