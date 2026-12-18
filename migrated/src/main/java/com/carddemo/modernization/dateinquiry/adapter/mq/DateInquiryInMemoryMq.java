package com.carddemo.modernization.dateinquiry.adapter.mq;

import com.carddemo.modernization.dateinquiry.application.DateInquiryConsole;
import com.carddemo.modernization.dateinquiry.application.DateInquiryEnvelope;
import com.carddemo.modernization.dateinquiry.application.DateInquiryQueueResult;
import com.carddemo.modernization.dateinquiry.application.DateInquiryQueues;
import com.carddemo.modernization.dateinquiry.application.DateInquiryReceipt;
import com.carddemo.modernization.dateinquiry.application.DateInquiryUnitOfWork;
import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Test and demo transport for the MQ port, the unit of work and the console. Gets and puts are held until
 * {@link #commit()}, as under MQGMO-SYNCPOINT / MQPMO-SYNCPOINT. The completion and reason codes it reports are
 * the ones its caller gives it: no MQ code value is assumed (OQ-6-3). A production adapter binds the same port to
 * the site's MQ client with the queue names from configuration.
 */
@BusinessRule({"BR-CODATE01-006", "BR-CODATE01-012", "BR-CODATE01-014"})
public final class DateInquiryInMemoryMq implements DateInquiryQueues, DateInquiryUnitOfWork, DateInquiryConsole {

    /** The operations a failure can be scripted for. */
    public enum Operation { OPEN_INPUT, OPEN_OUTPUT, RECEIVE, SEND_REPLY, SEND_ERROR, CLOSE }

    /** A request waiting on a queue. */
    public record Message(DateInquiryEnvelope envelope, String payload) {
    }

    private final DateInquiryQueueResult okResult;
    private final DateInquiryQueueResult noMessageResult;
    private final Map<String, Deque<Message>> waiting = new LinkedHashMap<>();
    private final Map<String, List<Message>> committed = new LinkedHashMap<>();
    private final List<Message> uncommittedGets = new ArrayList<>();
    private final List<Map.Entry<String, Message>> uncommittedPuts = new ArrayList<>();
    private final Map<String, Deque<DateInquiryQueueResult>> scripted = new LinkedHashMap<>();
    private final List<DateInquiryMqEvent> journal = new ArrayList<>();
    private final List<String> displayed = new ArrayList<>();

    /**
     * @param okResult        what a successful call reports
     * @param noMessageResult what a get that waited in vain reports (its reason is the transport's no-message code)
     */
    public DateInquiryInMemoryMq(DateInquiryQueueResult okResult, DateInquiryQueueResult noMessageResult) {
        this.okResult = okResult;
        this.noMessageResult = noMessageResult;
    }

    /** Puts a committed request on a queue. */
    public synchronized void enqueue(String queueName, DateInquiryEnvelope envelope, String payload) {
        waiting.computeIfAbsent(queueName, q -> new ArrayDeque<>()).addLast(new Message(envelope, payload));
    }

    /** The next call of {@code operation} on {@code queueName} reports {@code result} instead of succeeding. */
    public synchronized void failNext(Operation operation, String queueName, DateInquiryQueueResult result) {
        scripted.computeIfAbsent(operation + ":" + queueName, k -> new ArrayDeque<>()).addLast(result);
    }

    /** Committed messages on a queue, in put order. */
    public synchronized List<Message> committedOn(String queueName) {
        return List.copyOf(committed.getOrDefault(queueName, List.of()));
    }

    /** Puts not yet committed, as queue name and message. */
    public synchronized List<Map.Entry<String, Message>> uncommittedPuts() {
        return List.copyOf(uncommittedPuts);
    }

    /** Requests read but not yet committed. */
    public synchronized List<Message> uncommittedGets() {
        return List.copyOf(uncommittedGets);
    }

    public synchronized List<Message> waitingOn(String queueName) {
        return List.copyOf(waiting.getOrDefault(queueName, new ArrayDeque<>()));
    }

    public synchronized List<DateInquiryMqEvent> journal() {
        return List.copyOf(journal);
    }

    public synchronized List<String> displayed() {
        return List.copyOf(displayed);
    }

    @Override
    public synchronized DateInquiryQueueResult openForInput(String queueName) {
        return logged("OPEN-INPUT", queueName, null, "", outcome(Operation.OPEN_INPUT, queueName));
    }

    @Override
    public synchronized DateInquiryQueueResult openForOutput(String queueName) {
        return logged("OPEN-OUTPUT", queueName, null, "", outcome(Operation.OPEN_OUTPUT, queueName));
    }

    @Override
    public synchronized DateInquiryReceipt receive(String queueName, long waitMillis, DateInquiryEnvelope descriptor) {
        DateInquiryQueueResult failure = scripted(Operation.RECEIVE, queueName);
        if (failure != null) {
            logged("GET", queueName, descriptor, "", failure);
            return DateInquiryReceipt.failed(failure, descriptor);
        }
        Deque<Message> queue = waiting.getOrDefault(queueName, new ArrayDeque<>());
        if (queue.isEmpty()) {
            logged("GET", queueName, descriptor, "", noMessageResult);
            return DateInquiryReceipt.noMessage(noMessageResult, descriptor);
        }
        Message m = queue.removeFirst();
        uncommittedGets.add(m);
        logged("GET", queueName, m.envelope(), m.payload(), okResult);
        return DateInquiryReceipt.message(okResult, m.envelope(), m.payload());
    }

    @Override
    public synchronized DateInquiryQueueResult sendReply(String queueName, DateInquiryEnvelope descriptor, String payload) {
        return put(Operation.SEND_REPLY, queueName, descriptor, payload);
    }

    @Override
    public synchronized DateInquiryQueueResult sendError(String queueName, DateInquiryEnvelope descriptor, String payload) {
        return put(Operation.SEND_ERROR, queueName, descriptor, payload);
    }

    @Override
    public synchronized DateInquiryQueueResult close(String queueName) {
        return logged("CLOSE", queueName, null, "", outcome(Operation.CLOSE, queueName));
    }

    @Override
    public synchronized void commit() {
        for (Map.Entry<String, Message> put : uncommittedPuts) {
            committed.computeIfAbsent(put.getKey(), q -> new ArrayList<>()).add(put.getValue());
        }
        uncommittedPuts.clear();
        uncommittedGets.clear();
        journal.add(new DateInquiryMqEvent("COMMIT", "", null, "", true));
    }

    @Override
    public synchronized void show(String line) {
        displayed.add(line);
        journal.add(new DateInquiryMqEvent("DISPLAY", "", null, line, true));
    }

    private DateInquiryQueueResult put(Operation operation, String queueName, DateInquiryEnvelope descriptor, String payload) {
        DateInquiryQueueResult result = outcome(operation, queueName);
        if (result.ok()) {
            uncommittedPuts.add(Map.entry(queueName, new Message(descriptor, payload)));
        }
        return logged("PUT", queueName, descriptor, payload, result);
    }

    private DateInquiryQueueResult outcome(Operation operation, String queueName) {
        DateInquiryQueueResult failure = scripted(operation, queueName);
        return failure != null ? failure : okResult;
    }

    private DateInquiryQueueResult scripted(Operation operation, String queueName) {
        Deque<DateInquiryQueueResult> pending = scripted.get(operation + ":" + queueName);
        return pending == null || pending.isEmpty() ? null : pending.removeFirst();
    }

    private DateInquiryQueueResult logged(String operation, String queueName, DateInquiryEnvelope envelope, String payload,
            DateInquiryQueueResult result) {
        journal.add(new DateInquiryMqEvent(operation, queueName, envelope, payload, result.ok()));
        return result;
    }
}
