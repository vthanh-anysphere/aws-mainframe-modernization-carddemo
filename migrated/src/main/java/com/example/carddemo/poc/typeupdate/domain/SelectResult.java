package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.shared.domain.TransactionType;
import java.util.Optional;

/** SELECT TR_TYPE, TR_DESCRIPTION INTO :DCL-TR-TYPE, :DCL-TR-DESCRIPTION (COTRTUPC.cbl:1475-1482). */
public record SelectResult(SqlResult result, Optional<TransactionType> row) {

    public static SelectResult found(TransactionType row) {
        return new SelectResult(SqlResult.success(), Optional.of(row));
    }

    public static SelectResult notFound() {
        return new SelectResult(SqlResult.notFound(), Optional.empty());
    }
}
