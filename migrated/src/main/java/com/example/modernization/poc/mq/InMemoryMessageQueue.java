package com.example.modernization.poc.mq;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory {@link MessageQueue} for tests and for running the POC without a broker. Gets and puts
 * are held in one unit of work until {@link #commit()} or {@link #backout()}. A get on an empty
 * queue returns at once (the requested wait is recorded, not slept).
 *
 * <p>The condition and reason codes it returns are this adapter's own placeholders, not IBM MQ
 * values (CMQV is not in the export): success is 0/0, and the other outcomes use the codes given
 * to the constructor.
 */
public class InMemoryMessageQueue implements MessageQueue {

    public enum Op { OPEN, GET, PUT, CLOSE }

    /** Placeholder codes for the outcomes this adapter produces by itself. */
    public record Codes(MqStatus noMessage, MqStatus badHandle, MqStatus truncated) {
        public static Codes placeholders() {
            return new Codes(MqStatus.noMessage(9, 90001), MqStatus.failed(9, 90002), MqStatus.failed(9, 90003));
        }
    }

    private record Handle(String queue, OpenIntent intent) {}

    private record Entry(String queue, MqMessage message) {}

    private static final MqStatus OK = MqStatus.ok(0, 0);

    private final Codes codes;
    private final Map<String, Deque<MqMessage>> queues = new HashMap<>();
    private final Map<Integer, Handle> openHandles = new HashMap<>();
    private final Map<String, Deque<MqStatus>> injected = new HashMap<>();
    private final List<Entry> uncommittedGets = new ArrayList<>();
    private final List<Entry> uncommittedPuts = new ArrayList<>();
    private final List<String> journal = new ArrayList<>();
    private final List<Long> requestedWaits = new ArrayList<>();
    private int nextHandle = 101;
    private int nextMessageId = 1;

    public InMemoryMessageQueue() {
        this(Codes.placeholders());
    }

    public InMemoryMessageQueue(Codes codes) {
        this.codes = codes;
    }

    /** Puts a committed message on {@code queue}, assigning a message id when none is given. */
    public synchronized void send(String queue, MqMessage message) {
        queues.computeIfAbsent(queue, q -> new ArrayDeque<>()).addLast(withId(message));
    }

    /** Committed messages on {@code queue}, oldest first. */
    public synchronized List<MqMessage> messages(String queue) {
        return List.copyOf(queues.getOrDefault(queue, new ArrayDeque<>()));
    }

    /** Operations in call order, e.g. {@code GET CARD.DEMO.REQUEST -> OK} or {@code COMMIT}. */
    public synchronized List<String> journal() {
        return List.copyOf(journal);
    }

    public synchronized List<Long> requestedWaits() {
        return List.copyOf(requestedWaits);
    }

    /** The next {@code op} on {@code queue} returns {@code status} instead of being performed. */
    public synchronized void failNext(Op op, String queue, MqStatus status) {
        injected.computeIfAbsent(op + " " + queue, k -> new ArrayDeque<>()).addLast(status);
    }

    @Override
    public synchronized Opened open(String queueName, OpenIntent intent) {
        MqStatus fault = injectedFault(Op.OPEN, queueName);
        if (fault != null) {
            return new Opened(fault, 0);
        }
        int handle = nextHandle++;
        openHandles.put(handle, new Handle(queueName, intent));
        queues.computeIfAbsent(queueName, q -> new ArrayDeque<>());
        return new Opened(log("OPEN " + queueName + " " + intent, OK), handle);
    }

    @Override
    public synchronized Got get(int handle, long waitMillis, int bufferLength) {
        Handle h = openHandles.get(handle);
        if (h == null || h.intent() != OpenIntent.INPUT_SHARED) {
            return new Got(log("GET handle " + handle, codes.badHandle()), null);
        }
        MqStatus fault = injectedFault(Op.GET, h.queue());
        if (fault != null) {
            return new Got(fault, null);
        }
        Deque<MqMessage> q = queues.get(h.queue());
        if (q.isEmpty()) {
            requestedWaits.add(waitMillis);
            return new Got(log("GET " + h.queue() + " wait=" + waitMillis, codes.noMessage()), null);
        }
        if (q.peekFirst().payload().length() > bufferLength) {
            return new Got(log("GET " + h.queue(), codes.truncated()), null);
        }
        MqMessage m = q.removeFirst();
        uncommittedGets.add(new Entry(h.queue(), m));
        return new Got(log("GET " + h.queue(), OK), m);
    }

    @Override
    public synchronized MqStatus put(int handle, MqMessage message) {
        Handle h = openHandles.get(handle);
        if (h == null || h.intent() != OpenIntent.OUTPUT) {
            return log("PUT handle " + handle, codes.badHandle());
        }
        MqStatus fault = injectedFault(Op.PUT, h.queue());
        if (fault != null) {
            return fault;
        }
        uncommittedPuts.add(new Entry(h.queue(), withId(message)));
        return log("PUT " + h.queue(), OK);
    }

    @Override
    public synchronized MqStatus close(int handle) {
        Handle h = openHandles.get(handle);
        if (h == null) {
            return log("CLOSE handle " + handle, codes.badHandle());
        }
        MqStatus fault = injectedFault(Op.CLOSE, h.queue());
        if (fault != null) {
            return fault;
        }
        openHandles.remove(handle);
        return log("CLOSE " + h.queue(), OK);
    }

    @Override
    public synchronized void commit() {
        for (Entry e : uncommittedPuts) {
            queues.computeIfAbsent(e.queue(), q -> new ArrayDeque<>()).addLast(e.message());
        }
        uncommittedPuts.clear();
        uncommittedGets.clear();
        journal.add("COMMIT");
    }

    @Override
    public synchronized void backout() {
        for (int i = uncommittedGets.size() - 1; i >= 0; i--) {
            Entry e = uncommittedGets.get(i);
            queues.get(e.queue()).addFirst(e.message());
        }
        uncommittedGets.clear();
        uncommittedPuts.clear();
        journal.add("BACKOUT");
    }

    private MqStatus injectedFault(Op op, String queue) {
        Deque<MqStatus> d = injected.get(op + " " + queue);
        MqStatus fault = d == null ? null : d.pollFirst();
        return fault == null ? null : log(op + " " + queue, fault);
    }

    private MqStatus log(String what, MqStatus status) {
        journal.add(what + " -> " + status.completion());
        return status;
    }

    private MqMessage withId(MqMessage m) {
        if (m.messageId() != null) {
            return m;
        }
        String id = String.format("AMQ%021d", nextMessageId++);
        return new MqMessage(m.payload(), id, m.correlationId(), m.format(), m.replyToQueue());
    }
}
