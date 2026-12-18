package com.carddemo.modernization.reference.settlement.domain;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;

public record Payment(String paymentId, String accountId, Money amount, SettlementState state) {

    /** {@code PIC 9(7)V99}: unsigned, so a negative amount in a request is stored as its absolute value. */
    public static final PicNumber AMOUNT = PicNumber.of("9(7)V99");

    public Payment withState(SettlementState next) {
        return new Payment(paymentId, accountId, amount, next);
    }
}
