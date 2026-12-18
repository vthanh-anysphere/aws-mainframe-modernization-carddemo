package com.carddemo.modernization.reference.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.reference.settlement.adapter.memory.InMemoryAccountStore;
import com.carddemo.modernization.reference.settlement.adapter.memory.InMemoryPaymentStore;
import com.carddemo.modernization.reference.settlement.domain.Account;
import com.carddemo.modernization.reference.settlement.domain.SettlementState;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.state.Action;
import net.jqwik.api.state.ActionChain;
import net.jqwik.api.state.Transformer;

/**
 * Stateful property test of the settlement flow: random sequences of AUTH, STTL, RVSL and RJCT calls against the
 * real use case and a simple model. After every step the money is conserved and no balance goes negative.
 * This is the pattern for posting, settlement and other state-heavy batch or online flows.
 */
class SettlementStatefulPropertyTest {

    static final BigDecimal OPENING = new BigDecimal("500.00");

    /** The system under test plus the model: what each payment should hold or have posted. */
    static final class Harness {
        final InMemoryAccountStore accounts = new InMemoryAccountStore();
        final SettleTransaction tx = new SettleTransaction(accounts, new InMemoryPaymentStore());
        final Map<String, SettlementState> states = new LinkedHashMap<>();
        final Map<String, BigDecimal> amounts = new LinkedHashMap<>();

        Harness() {
            accounts.save(Account.open("ACC1", Money.of(OPENING.toPlainString(), Account.BALANCE)));
        }

        void call(String function, String payment, BigDecimal amount) {
            SettlementReply reply = tx.handle(new SettlementRequest(function, payment, "ACC1", amount));
            if (!reply.paymentState().isEmpty()) {
                states.put(payment, SettlementState.valueOf(reply.paymentState()));
                amounts.putIfAbsent(payment, amount);
            }
        }

        BigDecimal sumIn(SettlementState state) {
            return states.entrySet().stream().filter(e -> e.getValue() == state).map(e -> amounts.get(e.getKey()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        Account account() {
            return accounts.find("ACC1").orElseThrow();
        }
    }

    static final class CallAction implements Action.Independent<Harness> {
        @Override
        public Arbitrary<Transformer<Harness>> transformer() {
            Arbitrary<String> function = Arbitraries.of("AUTH", "STTL", "RVSL", "RJCT");
            Arbitrary<String> payment = Arbitraries.of("P1", "P2", "P3", "P4");
            Arbitrary<BigDecimal> amount = Arbitraries.bigDecimals().between(new BigDecimal("0.01"), new BigDecimal("400.00")).ofScale(2);
            return Combinators.combine(function, payment, amount)
                    .as((f, p, a) -> Transformer.mutate(f + " " + p + " " + a.toPlainString(), h -> h.call(f, p, a)));
        }
    }

    @Property(tries = 200)
    void moneyIsConservedAcrossAnySequenceOfCalls(@ForAll("calls") ActionChain<Harness> chain) {
        chain.withInvariant(h -> {
            Account a = h.account();
            assertThat(a.held().amount()).isEqualByComparingTo(h.sumIn(SettlementState.AUTHORISED));
            assertThat(a.ledgerBalance().amount()).isEqualByComparingTo(OPENING.subtract(h.sumIn(SettlementState.SETTLED)));
            assertThat(a.available().isNegative()).isFalse();
        }).run();
    }

    @Provide
    Arbitrary<ActionChain<Harness>> calls() {
        return ActionChain.startWith(Harness::new).withAction(new CallAction()).withMaxTransformations(30);
    }
}
