package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.SqlOutcome;

/** SQLCODE and :WS-RECORDS-COUNT of the count; the count is 0 when the SELECT failed, as the host variable was not set. */
public record RowCount(SqlOutcome outcome, int count) {

    public RowCount {
        if (count < 0 || !outcome.isSuccess() && count != 0) {
            throw new IllegalArgumentException("a failed count leaves WS-RECORDS-COUNT at 0");
        }
    }
}
