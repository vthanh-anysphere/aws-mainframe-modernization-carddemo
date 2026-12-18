package com.carddemo.modernization.reference.settlement.application;

import com.carddemo.modernization.reference.settlement.domain.Payment;
import java.util.Optional;

public interface PaymentStore {
    Optional<Payment> find(String paymentId);

    void save(Payment payment);
}
