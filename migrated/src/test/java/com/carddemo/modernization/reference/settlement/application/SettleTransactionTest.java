package com.carddemo.modernization.reference.settlement.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.reference.settlement.adapter.memory.InMemoryAccountStore;
import com.carddemo.modernization.reference.settlement.adapter.memory.InMemoryPaymentStore;
import com.carddemo.modernization.reference.settlement.domain.Account;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SettleTransactionTest {

    private InMemoryAccountStore accounts;
    private SettleTransaction tx;

    @BeforeEach
    void setUp() {
        accounts = new InMemoryAccountStore();
        accounts.save(Account.open("ACC1", Money.of("100.00", Account.BALANCE)));
        tx = new SettleTransaction(accounts, new InMemoryPaymentStore());
    }

    private SettlementReply call(String function, String payment, String amount) {
        return tx.handle(new SettlementRequest(function, payment, "ACC1", new BigDecimal(amount)));
    }

    @Test
    @DisplayName("REF-SETTLE-002 authorise holds funds only when they are available")
    void authoriseHoldsOrDeclines() {
        assertThat(call("AUTH", "P1", "60.00")).isEqualTo(new SettlementReply("00", "AUTHORISED", new BigDecimal("100.00"), new BigDecimal("60.00")));
        assertThat(call("AUTH", "P2", "50.00")).isEqualTo(new SettlementReply("04", "REJECTED", new BigDecimal("100.00"), new BigDecimal("60.00")));
    }

    @Test
    @DisplayName("REF-SETTLE-003 settle posts the hold; reverse releases or refunds")
    void settleAndReverse() {
        call("AUTH", "P1", "60.00");
        assertThat(call("STTL", "P1", "0")).isEqualTo(new SettlementReply("00", "SETTLED", new BigDecimal("40.00"), new BigDecimal("0.00")));
        assertThat(call("RVSL", "P1", "0")).isEqualTo(new SettlementReply("00", "REVERSED", new BigDecimal("100.00"), new BigDecimal("0.00")));
        call("AUTH", "P2", "30.00");
        assertThat(call("RVSL", "P2", "0").heldAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("REF-SETTLE-001 invalid transitions, unknown keys and functions leave everything unchanged")
    void invalidCallsChangeNothing() {
        assertThat(call("STTL", "NOPE", "0").returnCode()).isEqualTo("12");
        assertThat(call("XXXX", "P1", "1").returnCode()).isEqualTo("08");
        call("AUTH", "P1", "10.00");
        call("STTL", "P1", "0");
        assertThat(call("STTL", "P1", "0")).isEqualTo(new SettlementReply("08", "SETTLED", new BigDecimal("90.00"), new BigDecimal("0.00")));
    }
}
