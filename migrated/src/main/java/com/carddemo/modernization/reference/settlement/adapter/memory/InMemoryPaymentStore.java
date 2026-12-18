package com.carddemo.modernization.reference.settlement.adapter.memory;

import com.carddemo.modernization.reference.settlement.application.PaymentStore;
import com.carddemo.modernization.reference.settlement.domain.Payment;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class InMemoryPaymentStore implements PaymentStore {

    private final Map<String, Payment> payments = new LinkedHashMap<>();

    @Override
    public synchronized Optional<Payment> find(String paymentId) {
        return Optional.ofNullable(payments.get(paymentId));
    }

    @Override
    public synchronized void save(Payment payment) {
        payments.put(payment.paymentId(), payment);
    }
}
