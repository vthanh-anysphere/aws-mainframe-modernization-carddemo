package com.carddemo.modernization.reference.settlement.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.Optional;

/** Applies one event to a payment and its account. Pure: the caller loads and stores both. */
public final class Settlement {

    public record Outcome(ReplyCode code, Account account, Payment payment) {
    }

    private Settlement() {
    }

    @BusinessRule({"REF-SETTLE-001", "REF-SETTLE-002", "REF-SETTLE-003"})
    public static Outcome apply(Account account, Payment payment, SettlementEvent event) {
        Optional<SettlementState> next = SettlementMachine.next(payment.state(), event);
        if (next.isEmpty()) {
            return new Outcome(ReplyCode.INVALID_TRANSITION, account, payment);
        }
        return switch (event) {
            case AUTHORISE -> account.available().compareTo(payment.amount().moveTo(Account.BALANCE)) >= 0
                    ? new Outcome(ReplyCode.OK, account.hold(payment.amount()), payment.withState(next.get()))
                    : new Outcome(ReplyCode.DECLINED, account, payment.withState(SettlementState.REJECTED));
            case SETTLE -> new Outcome(ReplyCode.OK, account.post(payment.amount()), payment.withState(next.get()));
            case REVERSE -> new Outcome(ReplyCode.OK,
                    payment.state() == SettlementState.SETTLED ? account.refund(payment.amount()) : account.release(payment.amount()),
                    payment.withState(next.get()));
            case REJECT -> new Outcome(ReplyCode.OK, account, payment.withState(next.get()));
        };
    }
}
