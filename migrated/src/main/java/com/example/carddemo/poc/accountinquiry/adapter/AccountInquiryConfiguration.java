package com.example.carddemo.poc.accountinquiry.adapter;

import com.example.carddemo.poc.accountinquiry.application.ServiceSettings;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wiring for transaction CDRA. Only the settings are beans for now: the IBM MQ adapter (trigger monitor, queue
 * manager connection) is deferred until the queue manager and its objects are known (MIGRATION_NOTES.md, MQ
 * treatment), so the use case is assembled by that adapter, or by tests with the in-memory one.
 */
@Configuration(proxyBeanMethods = false)
public class AccountInquiryConfiguration {

    @Bean
    ServiceSettings accountInquirySettings(@Value("${accountinquiry.reply-queue}") String replyQueue,
                                           @Value("${accountinquiry.error-queue}") String errorQueue,
                                           @Value("${accountinquiry.wait-interval}") Duration waitInterval) {
        return new ServiceSettings(replyQueue, errorQueue, waitInterval);
    }
}
