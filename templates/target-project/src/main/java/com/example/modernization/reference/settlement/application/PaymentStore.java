package com.example.modernization.reference.settlement.application;

import com.example.modernization.reference.settlement.domain.Payment;
import java.util.Optional;

public interface PaymentStore {
    Optional<Payment> find(String paymentId);

    void save(Payment payment);
}
