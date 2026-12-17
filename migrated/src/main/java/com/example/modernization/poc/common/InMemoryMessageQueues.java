package com.example.modernization.poc.common;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Deterministic in-memory queues for tests and local runs. Failures can be injected per queue. */
public class InMemoryMessageQueues implements MessageQueues {
    private final Map<String, Deque<Message>> queues = new LinkedHashMap<>();
    private final Set<String> open = new HashSet<>();
    private final Map<String, Result> failOpen = new LinkedHashMap<>();
    private final Map<String, Result> failPut = new LinkedHashMap<>();
    private final Map<String, Result> failGet = new LinkedHashMap<>();
    private final List<String> log = new ArrayList<>();
    private int commits;

    public InMemoryMessageQueues send(String queue, Message m) {
        queues.computeIfAbsent(queue, q -> new ArrayDeque<>()).addLast(m);
        return this;
    }

    public List<Message> messages(String queue) {
        return List.copyOf(queues.getOrDefault(queue, new ArrayDeque<>()));
    }

    public void failOpen(String queue, Result r) { failOpen.put(queue, r); }
    public void failPut(String queue, Result r) { failPut.put(queue, r); }
    public void failGet(String queue, Result r) { failGet.put(queue, r); }
    public List<String> log() { return List.copyOf(log); }
    public int commits() { return commits; }
    public boolean isOpen(String queue) { return open.contains(queue); }

    @Override
    public Result open(String queueName) {
        log.add("OPEN " + queueName);
        Result r = failOpen.get(queueName);
        if (r != null) {
            return r;
        }
        open.add(queueName);
        queues.computeIfAbsent(queueName, q -> new ArrayDeque<>());
        return Result.OK;
    }

    @Override
    public GetResult get(String queueName, long waitMillis, int maxLength) {
        log.add("GET " + queueName);
        Result r = failGet.get(queueName);
        if (r != null) {
            return new GetResult(r, Optional.empty());
        }
        Deque<Message> q = queues.getOrDefault(queueName, new ArrayDeque<>());
        Message m = q.peekFirst();
        if (m == null) {
            return new GetResult(new Result(MQCC_FAILED, MQRC_NO_MSG_AVAILABLE), Optional.empty());
        }
        if (m.body().length() > maxLength) {
            return new GetResult(new Result(MQCC_FAILED, MQRC_TRUNCATED_MSG_FAILED), Optional.empty());
        }
        q.pollFirst();
        return new GetResult(Result.OK, Optional.of(m));
    }

    @Override
    public Result put(String queueName, Message message) {
        log.add("PUT " + queueName);
        Result r = failPut.get(queueName);
        if (r != null) {
            return r;
        }
        queues.computeIfAbsent(queueName, q -> new ArrayDeque<>()).addLast(message);
        return Result.OK;
    }

    @Override
    public Result close(String queueName) {
        log.add("CLOSE " + queueName);
        open.remove(queueName);
        return Result.OK;
    }

    @Override
    public void commit() {
        log.add("COMMIT");
        commits++;
    }
}
