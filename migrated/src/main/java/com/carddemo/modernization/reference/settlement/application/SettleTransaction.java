package com.carddemo.modernization.reference.settlement.application;

import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.reference.settlement.domain.Account;
import com.carddemo.modernization.reference.settlement.domain.Payment;
import com.carddemo.modernization.reference.settlement.domain.ReplyCode;
import com.carddemo.modernization.reference.settlement.domain.Settlement;
import com.carddemo.modernization.reference.settlement.domain.SettlementEvent;
import com.carddemo.modernization.reference.settlement.domain.SettlementState;
import java.math.BigDecimal;
import java.util.Optional;

/**
 * The online transaction as a use case: decode the function code, load, apply the domain event, store, reply.
 * The reply always has the same shape, including for unknown keys and functions, because callers read it blind.
 */
public final class SettleTransaction {

    private final AccountStore accounts;
    private final PaymentStore payments;

    public SettleTransaction(AccountStore accounts, PaymentStore payments) {
        this.accounts = accounts;
        this.payments = payments;
    }

    public SettlementReply handle(SettlementRequest request) {
        Optional<SettlementEvent> event = eventOf(request.function());
        Optional<Account> account = accounts.find(request.accountId());
        if (event.isEmpty() || account.isEmpty()) {
            return reply(event.isEmpty() ? ReplyCode.INVALID_TRANSITION : ReplyCode.NOT_FOUND, "", account);
        }
        Optional<Payment> existing = payments.find(request.paymentId());
        if (existing.isEmpty() && event.get() != SettlementEvent.AUTHORISE) {
            return reply(ReplyCode.NOT_FOUND, "", account);
        }
        Payment payment = existing.orElseGet(() -> new Payment(request.paymentId(), request.accountId(),
                Payment.AMOUNT.store(request.amount(), CobolRounding.TRUNCATION), SettlementState.PENDING));
        Settlement.Outcome outcome = Settlement.apply(account.get(), payment, event.get());
        accounts.save(outcome.account());
        payments.save(outcome.payment());
        return reply(outcome.code(), outcome.payment().state().name(), Optional.of(outcome.account()));
    }

    private static Optional<SettlementEvent> eventOf(String function) {
        return switch (function == null ? "" : function) {
            case "AUTH" -> Optional.of(SettlementEvent.AUTHORISE);
            case "STTL" -> Optional.of(SettlementEvent.SETTLE);
            case "RVSL" -> Optional.of(SettlementEvent.REVERSE);
            case "RJCT" -> Optional.of(SettlementEvent.REJECT);
            default -> Optional.empty();
        };
    }

    private static SettlementReply reply(ReplyCode code, String state, Optional<Account> account) {
        BigDecimal ledger = account.map(a -> a.ledgerBalance().amount()).orElse(BigDecimal.ZERO.setScale(2));
        BigDecimal held = account.map(a -> a.held().amount()).orElse(BigDecimal.ZERO.setScale(2));
        return new SettlementReply(code.code(), state, ledger, held);
    }
}
