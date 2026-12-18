package com.example.carddemo.poc.accountinquiry.adapter.memory;

import com.example.carddemo.poc.accountinquiry.application.ErrorQueue;
import com.example.carddemo.poc.accountinquiry.application.GetResult;
import com.example.carddemo.poc.accountinquiry.application.MqOutcome;
import com.example.carddemo.poc.accountinquiry.application.ReplyMessage;
import com.example.carddemo.poc.accountinquiry.application.ReplyQueue;
import com.example.carddemo.poc.accountinquiry.application.RequestMessage;
import com.example.carddemo.poc.accountinquiry.application.RequestQueue;
import com.example.carddemo.poc.accountinquiry.application.TriggerResult;
import com.example.carddemo.poc.accountinquiry.application.TriggerSource;
import com.example.carddemo.poc.accountinquiry.application.UnitOfWork;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test and demo adapter: one queue manager with the request, reply and error queues, a journal of every call in
 * order, and scripted failures. It knows no MQ code values: the outcome of a successful call is given to the
 * constructor and each failure is scripted with its codes, so tests choose them and no value is invented here.
 */
public final class InMemoryQueueManager {

    /** The call a scripted failure applies to. */
    public enum Call { OPEN, GET, PUT, CLOSE }

    private final MqOutcome success;
    private final Map<String, Deque<RequestMessage>> pending = new LinkedHashMap<>();
    private final Map<String, List<String>> delivered = new LinkedHashMap<>();
    private final Map<String, Deque<MqOutcome>> failures = new LinkedHashMap<>();
    private final List<String> journal = new ArrayList<>();
    private final List<ReplyMessage> replies = new ArrayList<>();

    public InMemoryQueueManager(MqOutcome success) {
        this.success = success;
    }

    /** A requester's MQPUT onto a request queue. */
    public void enqueue(String queueName, RequestMessage message) {
        pending.computeIfAbsent(queueName, q -> new ArrayDeque<>()).addLast(message);
    }

    /** The next {@code call} on {@code queueName} fails with this outcome. */
    public void failNext(Call call, String queueName, MqOutcome failure) {
        failures.computeIfAbsent(call + " " + queueName, k -> new ArrayDeque<>()).addLast(failure);
    }

    public List<String> journal() {
        return List.copyOf(journal);
    }

    public List<ReplyMessage> replies() {
        return List.copyOf(replies);
    }

    /** Message bodies put on a queue, in put order. */
    public List<String> delivered(String queueName) {
        return List.copyOf(delivered.getOrDefault(queueName, List.of()));
    }

    public TriggerSource trigger(String requestQueue) {
        return () -> {
            journal.add("RETRIEVE");
            return new TriggerResult.Retrieved(requestQueue);
        };
    }

    public TriggerSource failedTrigger(int resp, int resp2) {
        return () -> {
            journal.add("RETRIEVE");
            return new TriggerResult.Failed(resp, resp2);
        };
    }

    public UnitOfWork unitOfWork() {
        return () -> journal.add("SYNCPOINT");
    }

    public RequestQueue requestQueue() {
        return new RequestQueue() {
            private final Handle handle = new Handle();

            @Override
            public MqOutcome open(String queueName) {
                return handle.open(queueName);
            }

            @Override
            public GetResult receive(Duration waitInterval) {
                MqOutcome outcome = call(Call.GET, handle.name());
                if (!outcome.ok()) {
                    return new GetResult.Failed(outcome);
                }
                Deque<RequestMessage> queue = pending.getOrDefault(handle.name(), new ArrayDeque<>());
                return queue.isEmpty() ? new GetResult.NoMessage() : new GetResult.Received(queue.removeFirst(), outcome);
            }

            @Override
            public MqOutcome close() {
                return call(Call.CLOSE, handle.name());
            }
        };
    }

    public ReplyQueue replyQueue() {
        return new ReplyQueue() {
            private final Handle handle = new Handle();

            @Override
            public MqOutcome open(String queueName) {
                return handle.open(queueName);
            }

            @Override
            public MqOutcome send(ReplyMessage reply) {
                MqOutcome outcome = call(Call.PUT, handle.name());
                if (outcome.ok()) {
                    replies.add(reply);
                    delivered.computeIfAbsent(handle.name(), q -> new ArrayList<>()).add(reply.body());
                }
                return outcome;
            }

            @Override
            public MqOutcome close() {
                return call(Call.CLOSE, handle.name());
            }
        };
    }

    public ErrorQueue errorQueue() {
        return new ErrorQueue() {
            private final Handle handle = new Handle();

            @Override
            public MqOutcome open(String queueName) {
                return handle.open(queueName);
            }

            @Override
            public MqOutcome send(String errorRecord) {
                MqOutcome outcome = call(Call.PUT, handle.name());
                if (outcome.ok()) {
                    delivered.computeIfAbsent(handle.name(), q -> new ArrayList<>()).add(errorRecord);
                }
                return outcome;
            }

            @Override
            public MqOutcome close() {
                return call(Call.CLOSE, handle.name());
            }
        };
    }

    private MqOutcome call(Call call, String queueName) {
        journal.add("MQ" + call + " " + queueName);
        Deque<MqOutcome> scripted = failures.get(call + " " + queueName);
        return scripted == null || scripted.isEmpty() ? success : scripted.removeFirst();
    }

    /** The queue name an MQOPEN bound the object handle to. */
    private final class Handle {
        private String name = "";

        MqOutcome open(String queueName) {
            name = queueName;
            return call(Call.OPEN, queueName);
        }

        String name() {
            return name;
        }
    }
}
