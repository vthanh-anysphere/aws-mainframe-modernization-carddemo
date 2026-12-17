package com.example.modernization.poc.mq;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InMemoryMessageQueueTest {
    private final InMemoryMessageQueue mq = new InMemoryMessageQueue();

    @Test
    void getsAndPutsStayInTheUnitOfWorkUntilCommit() {
        mq.send("IN", MqMessage.text("one", null, null, null));
        int in = mq.open("IN", MessageQueue.OpenIntent.INPUT_SHARED).handle();
        int out = mq.open("OUT", MessageQueue.OpenIntent.OUTPUT).handle();

        MessageQueue.Got got = mq.get(in, 5000, 1000);
        assertThat(got.status().isOk()).isTrue();
        assertThat(got.message().messageId()).isNotNull();
        assertThat(mq.put(out, MqMessage.text("reply", "ID", null, null)).isOk()).isTrue();
        assertThat(mq.messages("IN")).isEmpty();
        assertThat(mq.messages("OUT")).isEmpty();

        mq.commit();
        assertThat(mq.messages("OUT")).extracting(MqMessage::payload).containsExactly("reply");
    }

    @Test
    void backoutRestoresGetsInOrderAndDropsPuts() {
        mq.send("IN", MqMessage.text("one", null, null, null));
        mq.send("IN", MqMessage.text("two", null, null, null));
        int in = mq.open("IN", MessageQueue.OpenIntent.INPUT_SHARED).handle();
        int out = mq.open("OUT", MessageQueue.OpenIntent.OUTPUT).handle();
        mq.get(in, 0, 1000);
        mq.get(in, 0, 1000);
        mq.put(out, MqMessage.text("reply", null, null, null));

        mq.backout();
        assertThat(mq.messages("IN")).extracting(MqMessage::payload).containsExactly("one", "two");
        assertThat(mq.messages("OUT")).isEmpty();
    }

    @Test
    void emptyQueueReturnsNoMessageWithoutWaiting() {
        int in = mq.open("IN", MessageQueue.OpenIntent.INPUT_SHARED).handle();
        long start = System.nanoTime();
        MessageQueue.Got got = mq.get(in, 5000, 1000);
        assertThat(System.nanoTime() - start).isLessThan(1_000_000_000L);
        assertThat(got.status().completion()).isEqualTo(MqStatus.Completion.NO_MESSAGE_AVAILABLE);
        assertThat(mq.requestedWaits()).containsExactly(5000L);
    }

    @Test
    void closedHandleAndOversizedMessageFail() {
        mq.send("IN", MqMessage.text("x".repeat(1001), null, null, null));
        int in = mq.open("IN", MessageQueue.OpenIntent.INPUT_SHARED).handle();
        assertThat(mq.get(in, 0, 1000).status().completion()).isEqualTo(MqStatus.Completion.FAILED);
        assertThat(mq.messages("IN")).hasSize(1);
        assertThat(mq.close(in).isOk()).isTrue();
        assertThat(mq.close(in).isOk()).isFalse();
    }
}
