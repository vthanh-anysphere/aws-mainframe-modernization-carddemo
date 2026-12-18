package com.example.carddemo.reference.settlement.adapter;

import com.example.carddemo.reference.settlement.adapter.memory.InMemoryAccountStore;
import com.example.carddemo.reference.settlement.adapter.memory.InMemoryPaymentStore;
import com.example.carddemo.reference.settlement.application.AccountStore;
import com.example.carddemo.reference.settlement.application.PaymentStore;
import com.example.carddemo.reference.settlement.application.SettleTransaction;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Profile(SettlementConfiguration.PROFILE)
@Configuration(proxyBeanMethods = false)
public class SettlementConfiguration {

    /** Reference slices start only with this profile; a production deployment never enables it. */
    public static final String PROFILE = "reference";

    @Bean
    AccountStore accountStore() {
        return new InMemoryAccountStore();
    }

    @Bean
    PaymentStore paymentStore() {
        return new InMemoryPaymentStore();
    }

    @Bean
    SettleTransaction settleTransaction(AccountStore accounts, PaymentStore payments) {
        return new SettleTransaction(accounts, payments);
    }
}
