package com.example.modernization.poc.mq;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Binds the MQ settings. Until the Spring JMS adapter exists (MIGRATION_NOTES.md), the in-memory
 * adapter is the only {@link MessageQueue}; any other MessageQueue bean replaces it.
 */
@Configuration
@EnableConfigurationProperties({QueueNames.class, MqSettings.class})
public class MqConfiguration {

    @Bean
    @ConditionalOnMissingBean(MessageQueue.class)
    public MessageQueue inMemoryMessageQueue() {
        return new InMemoryMessageQueue();
    }
}
