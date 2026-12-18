package com.carddemo.modernization.accountinquiry.adapter.memory;

import com.carddemo.modernization.accountinquiry.application.AcctInquiryInbound;
import com.carddemo.modernization.accountinquiry.application.AcctInquiryMessaging;
import com.carddemo.modernization.accountinquiry.application.AcctInquiryMqStatus;
import com.carddemo.modernization.accountinquiry.application.AcctInquiryOutbound;
import com.carddemo.modernization.accountinquiry.application.AcctInquiryReceipt;
import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Test and demo transport for the account-inquiry messaging port. It keeps the unit of work: replies and error
 * records put since the last commit are pending and become delivered on {@link #commit()}. Its completion and
 * reason codes are its own ({@link #OK}, {@link #EMPTY}), not IBM MQ values (OQ-6-3); the status of an operation
 * (a failure, or a completion with chosen codes) is scripted with {@link #scriptNext}.
 */
public final class InMemoryAcctInquiryMessaging implements AcctInquiryMessaging {

    /** Every operation of the port, in the order the event log names them. */
    public enum Operation { OPEN_ERROR, OPEN_REQUEST, OPEN_REPLY, RECEIVE, SEND_REPLY, SEND_ERROR, COMMIT, CLOSE_REQUEST, CLOSE_REPLY, CLOSE_ERROR }

    /** Completion of this transport. */
    public static final AcctInquiryMqStatus OK = AcctInquiryMqStatus.ok(0, 0);
    /** "No message within the wait interval" of this transport. */
    public static final AcctInquiryMqStatus EMPTY = AcctInquiryMqStatus.failed(1, 1);

    private final Deque<AcctInquiryInbound> requests = new ArrayDeque<>();
    private final Map<Operation, Deque<AcctInquiryMqStatus>> scripted = new EnumMap<>(Operation.class);
    private final List<String> events = new ArrayList<>();
    private final List<AcctInquiryOutbound> pendingReplies = new ArrayList<>();
    private final List<AcctInquiryOutbound> pendingErrors = new ArrayList<>();
    private final List<AcctInquiryOutbound> deliveredReplies = new ArrayList<>();
    private final List<AcctInquiryOutbound> deliveredErrors = new ArrayList<>();
    private final List<String> openedQueues = new ArrayList<>();
    private final List<Integer> waitIntervals = new ArrayList<>();

    public synchronized void enqueue(AcctInquiryInbound request) {
        requests.addLast(request);
    }

    /** The next call of {@code operation} returns {@code status}; further scripted statuses queue up behind it. */
    public synchronized void scriptNext(Operation operation, AcctInquiryMqStatus status) {
        scripted.computeIfAbsent(operation, o -> new ArrayDeque<>()).addLast(status);
    }

    @Override
    @BusinessRule("BR-COACCT01-005")
    public synchronized AcctInquiryMqStatus openErrorQueue(String queueName) {
        openedQueues.add(queueName);
        return outcome(Operation.OPEN_ERROR, queueName);
    }

    @Override
    @BusinessRule("BR-COACCT01-005")
    public synchronized AcctInquiryMqStatus openRequestQueue(String queueName) {
        openedQueues.add(queueName);
        return outcome(Operation.OPEN_REQUEST, queueName);
    }

    @Override
    @BusinessRule("BR-COACCT01-005")
    public synchronized AcctInquiryMqStatus openReplyQueue(String queueName) {
        openedQueues.add(queueName);
        return outcome(Operation.OPEN_REPLY, queueName);
    }

    @Override
    @BusinessRule("BR-COACCT01-007")
    public synchronized AcctInquiryReceipt receiveRequest(int waitIntervalMillis) {
        waitIntervals.add(waitIntervalMillis);
        AcctInquiryMqStatus status = outcome(Operation.RECEIVE, "");
        if (!status.completedOk()) {
            return AcctInquiryReceipt.failed(status);
        }
        AcctInquiryInbound next = requests.pollFirst();
        if (next == null) {
            events.set(events.size() - 1, Operation.RECEIVE + " empty");
            return AcctInquiryReceipt.noMessage(EMPTY);
        }
        return AcctInquiryReceipt.received(status, next);
    }

    @Override
    @BusinessRule("BR-COACCT01-016")
    public synchronized AcctInquiryMqStatus sendReply(AcctInquiryOutbound message) {
        AcctInquiryMqStatus status = outcome(Operation.SEND_REPLY, "");
        if (status.completedOk()) {
            pendingReplies.add(message);
        }
        return status;
    }

    @Override
    @BusinessRule("BR-COACCT01-019")
    public synchronized AcctInquiryMqStatus sendError(AcctInquiryOutbound message) {
        AcctInquiryMqStatus status = outcome(Operation.SEND_ERROR, "");
        if (status.completedOk()) {
            pendingErrors.add(message);
        }
        return status;
    }

    @Override
    @BusinessRule("BR-COACCT01-006")
    public synchronized void commit() {
        events.add(Operation.COMMIT.name());
        deliveredReplies.addAll(pendingReplies);
        deliveredErrors.addAll(pendingErrors);
        pendingReplies.clear();
        pendingErrors.clear();
    }

    @Override
    public synchronized AcctInquiryMqStatus closeRequestQueue() {
        return outcome(Operation.CLOSE_REQUEST, "");
    }

    @Override
    public synchronized AcctInquiryMqStatus closeReplyQueue() {
        return outcome(Operation.CLOSE_REPLY, "");
    }

    @Override
    public synchronized AcctInquiryMqStatus closeErrorQueue() {
        return outcome(Operation.CLOSE_ERROR, "");
    }

    /** Operations in call order, e.g. {@code OPEN_ERROR CARD.DEMO.ERROR}, {@code RECEIVE}, {@code SEND_REPLY failed}. */
    public synchronized List<String> events() {
        return List.copyOf(events);
    }

    public synchronized List<String> openedQueues() {
        return List.copyOf(openedQueues);
    }

    public synchronized List<Integer> waitIntervals() {
        return List.copyOf(waitIntervals);
    }

    public synchronized List<AcctInquiryOutbound> pendingReplies() {
        return List.copyOf(pendingReplies);
    }

    public synchronized List<AcctInquiryOutbound> deliveredReplies() {
        return List.copyOf(deliveredReplies);
    }

    /** Error records put, delivered or not: the legacy leaves the outcome of the last unit of work to task end. */
    public synchronized List<AcctInquiryOutbound> errorRecords() {
        List<AcctInquiryOutbound> all = new ArrayList<>(deliveredErrors);
        all.addAll(pendingErrors);
        return List.copyOf(all);
    }

    private AcctInquiryMqStatus outcome(Operation operation, String detail) {
        Deque<AcctInquiryMqStatus> next = scripted.get(operation);
        AcctInquiryMqStatus status = next == null || next.isEmpty() ? OK : next.pollFirst();
        String event = detail.isEmpty() ? operation.name() : operation.name() + " " + detail;
        events.add(status.completedOk() ? event : event + " failed");
        return status;
    }
}
