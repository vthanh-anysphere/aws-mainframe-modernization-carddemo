package com.carddemo.modernization.reference.settlement.domain;

import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;

/** Ledger balance and the amount held by authorised, unsettled payments. Every change returns a new account. */
public record Account(String accountId, Money ledgerBalance, Money held) {

    /** {@code PIC S9(9)V99} for both balances. */
    public static final PicNumber BALANCE = PicNumber.of("S9(9)V99");

    public static Account open(String accountId, Money ledgerBalance) {
        return new Account(accountId, ledgerBalance.moveTo(BALANCE), Money.zero(BALANCE));
    }

    public Money available() {
        return BALANCE.store(ledgerBalance.amount().subtract(held.amount()), CobolRounding.TRUNCATION);
    }

    Account hold(Money amount) {
        return new Account(accountId, ledgerBalance, held.add(amount, CobolRounding.TRUNCATION));
    }

    Account release(Money amount) {
        return new Account(accountId, ledgerBalance, held.subtract(amount, CobolRounding.TRUNCATION));
    }

    Account post(Money amount) {
        return new Account(accountId, ledgerBalance.subtract(amount, CobolRounding.TRUNCATION), held.subtract(amount, CobolRounding.TRUNCATION));
    }

    Account refund(Money amount) {
        return new Account(accountId, ledgerBalance.add(amount, CobolRounding.TRUNCATION), held);
    }
}
