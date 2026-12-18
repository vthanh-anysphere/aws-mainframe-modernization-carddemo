package com.carddemo.modernization.transactiontype.adapter.batch;

import com.carddemo.modernization.transactiontype.adapter.jdbc.SchemaMigrationJob;
import com.carddemo.modernization.transactiontype.adapter.jdbc.TransactionTypeDbProperties;
import com.carddemo.modernization.transactiontype.application.MaintainTransactionTypes;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wiring for the transaction type slice; nothing connects to the database until a job runs. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TransactionTypeDbProperties.class)
public class TransactionTypeConfiguration {

    @Bean
    MaintainTransactionTypes maintainTransactionTypes() {
        return new MaintainTransactionTypes();
    }

    @Bean
    TransactionTypeMaintenanceJob transactionTypeMaintenanceJob(MaintainTransactionTypes useCase, TransactionTypeDbProperties db) {
        return new TransactionTypeMaintenanceJob(useCase, db);
    }

    @Bean
    SchemaMigrationJob schemaMigrationJob(TransactionTypeDbProperties db) {
        return new SchemaMigrationJob(db);
    }
}
