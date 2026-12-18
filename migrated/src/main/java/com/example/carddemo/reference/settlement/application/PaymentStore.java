package com.example.carddemo.reference.settlement.application;

import com.example.carddemo.reference.settlement.domain.Payment;
import java.util.Optional;

public interface PaymentStore {
    Optional<Payment> find(String paymentId);

    void save(Payment payment);
}
