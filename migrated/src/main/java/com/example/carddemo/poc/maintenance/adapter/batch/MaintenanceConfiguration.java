package com.example.carddemo.poc.maintenance.adapter.batch;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Framework wiring stays in the adapter; the use case is built per run because it needs that run's connection. */
@Configuration(proxyBeanMethods = false)
public class MaintenanceConfiguration {

    @Bean
    TransactionTypeMaintenanceJob transactionTypeMaintenanceJob() {
        return new TransactionTypeMaintenanceJob();
    }
}
