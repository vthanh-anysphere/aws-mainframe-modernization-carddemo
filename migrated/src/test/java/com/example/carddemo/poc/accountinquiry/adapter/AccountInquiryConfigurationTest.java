package com.example.carddemo.poc.accountinquiry.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.accountinquiry.application.ServiceSettings;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class AccountInquiryConfigurationTest {

    @Autowired
    private ServiceSettings settings;

    @Test
    @DisplayName("BR-COACCT01-001 BR-COACCT01-013 the configured queues and wait are the legacy literals")
    void legacyValues() {
        // COACCT01.cbl:198 (reply queue), :294 (error queue), :336 (MOVE 5000 TO MQGMO-WAITINTERVAL, milliseconds).
        assertThat(settings).isEqualTo(new ServiceSettings("CARD.DEMO.REPLY.ACCT", "CARD.DEMO.ERROR", Duration.ofMillis(5000)));
    }
}
