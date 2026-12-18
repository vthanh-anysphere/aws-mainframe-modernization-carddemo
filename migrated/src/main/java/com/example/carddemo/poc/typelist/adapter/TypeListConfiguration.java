package com.example.carddemo.poc.typelist.adapter;

import com.example.carddemo.poc.typelist.adapter.jdbc.JdbcTransactionTypeList;
import com.example.carddemo.poc.typelist.adapter.legacy.CicsProgramNavigation;
import com.example.carddemo.poc.typelist.adapter.legacy.CotrtupcGateway;
import com.example.carddemo.poc.typelist.adapter.legacy.DiagnosticSqlMessageFormatter;
import com.example.carddemo.poc.typelist.application.ListTransactionTypes;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** The list transaction starts only when its database is configured; a default context has no DataSource. */
@ConditionalOnProperty(TypeListConfiguration.JDBC_URL)
@Configuration(proxyBeanMethods = false)
public class TypeListConfiguration {

    public static final String JDBC_URL = "carddemo.typelist.jdbc-url";

    @Bean
    ListTransactionTypes listTransactionTypes(@Value("${" + JDBC_URL + "}") String url) {
        return new ListTransactionTypes(new JdbcTransactionTypeList(new DriverManagerDataSource(url)),
                new DiagnosticSqlMessageFormatter(), new CicsProgramNavigation(), new CotrtupcGateway());
    }

    @Bean
    Clock typeListClock() {
        return Clock.systemDefaultZone();
    }
}
