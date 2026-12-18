package com.example.carddemo.poc.typeupdate.adapter;

import com.example.carddemo.poc.typeupdate.adapter.jdbc.JdbcTransactionTypeTable;
import com.example.carddemo.poc.typeupdate.adapter.legacy.XctlHandOffFacade;
import com.example.carddemo.poc.typeupdate.application.LegacyProgramFacade;
import com.example.carddemo.poc.typeupdate.application.TaskClock;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Wiring for transaction CTTU. It starts only when the database is named; the URL names the database only and
 * credentials come from the platform, as for the pilot job.
 */
@ConditionalOnProperty(TypeUpdateConfiguration.JDBC_URL)
@Configuration(proxyBeanMethods = false)
public class TypeUpdateConfiguration {

    public static final String JDBC_URL = "carddemo.typeupdate.jdbc-url";

    @Bean
    TaskTables typeUpdateTaskTables(@Value("${" + JDBC_URL + "}") String jdbcUrl) {
        DataSource db = new DriverManagerDataSource(jdbcUrl);
        return () -> JdbcTransactionTypeTable.open(db);
    }

    @Bean
    LegacyProgramFacade typeUpdateLegacyFacade() {
        return new XctlHandOffFacade();
    }

    @Bean
    TaskClock typeUpdateClock() {
        return new SystemTaskClock();
    }
}
