package com.example.carddemo.poc.dateinquiry.adapter;

import com.example.carddemo.poc.dateinquiry.adapter.clock.SystemCicsClock;
import com.example.carddemo.poc.dateinquiry.application.CicsClock;
import com.example.carddemo.poc.dateinquiry.application.ServiceSettings;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wiring for transaction CDRD. The IBM MQ adapter is deferred (MIGRATION_NOTES.md, MQ treatment), so the use case
 * is assembled by that adapter, or by tests with the in-memory one; the settings and the clock are ready for it.
 */
@Configuration(proxyBeanMethods = false)
public class DateInquiryConfiguration {

    @Bean
    ServiceSettings dateInquirySettings(@Value("${dateinquiry.reply-queue}") String replyQueue,
                                        @Value("${dateinquiry.error-queue}") String errorQueue,
                                        @Value("${dateinquiry.wait-interval}") Duration waitInterval,
                                        @Value("${dateinquiry.time-separator}") String timeSeparator) {
        return new ServiceSettings(replyQueue, errorQueue, waitInterval, timeSeparator);
    }

    @Bean
    CicsClock dateInquiryClock() {
        return new SystemCicsClock(Clock.systemDefaultZone());
    }
}
