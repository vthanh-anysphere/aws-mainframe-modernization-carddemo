package com.carddemo.modernization.transactiontype.adapter.jdbc;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bound from {@code transactiontype.db.*}; the password comes from the environment, never from a file. */
@ConfigurationProperties("transactiontype.db")
public record TransactionTypeDbProperties(String url, String user, String password) {
}
