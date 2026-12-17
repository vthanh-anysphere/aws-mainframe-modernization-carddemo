package com.example.modernization.poc.mq;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class MqConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(MqConfiguration.class, Codate01Service.class);

    @Test
    void legacyQueueNamesAndWaitAreTheDefaults() {
        runner.run(ctx -> {
            assertThat(ctx.getBean(QueueNames.class)).isEqualTo(QueueNames.legacy());
            assertThat(ctx.getBean(MqSettings.class)).isEqualTo(MqSettings.legacy());
            assertThat(ctx.getBean(MessageQueue.class)).isInstanceOf(InMemoryMessageQueue.class);
            assertThat(ctx).hasSingleBean(Codate01Service.class);
        });
    }

    @Test
    void queueNamesAndWaitAreConfigurable() {
        runner.withPropertyValues("carddemo.mq.queues.error=TEST.ERROR", "carddemo.mq.wait-interval-ms=10")
                .run(ctx -> {
                    assertThat(ctx.getBean(QueueNames.class).error()).isEqualTo("TEST.ERROR");
                    assertThat(ctx.getBean(QueueNames.class).accountReply()).isEqualTo("CARD.DEMO.REPLY.ACCT");
                    assertThat(ctx.getBean(MqSettings.class).waitIntervalMs()).isEqualTo(10);
                });
    }
}
