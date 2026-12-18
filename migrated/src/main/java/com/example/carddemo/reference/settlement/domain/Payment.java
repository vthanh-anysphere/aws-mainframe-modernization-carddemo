package com.example.carddemo.reference.settlement.domain;

import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;

public record Payment(String paymentId, String accountId, Money amount, SettlementState state) {

    /** {@code PIC 9(7)V99}: unsigned, so a negative amount in a request is stored as its absolute value. */
    public static final PicNumber AMOUNT = PicNumber.of("9(7)V99");

    public Payment withState(SettlementState next) {
        return new Payment(paymentId, accountId, amount, next);
    }
}
