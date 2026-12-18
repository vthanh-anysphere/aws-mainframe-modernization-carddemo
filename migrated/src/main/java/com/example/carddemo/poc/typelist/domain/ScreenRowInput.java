package com.example.carddemo.poc.typelist.domain;

/** One list row of map CTRTLIA as received: TRTSELnI X(1), TRTTYPnI X(2), TRTYPDnI X(50) (app/app-transaction-type-db2/cpy-bms/COTRTLI.cpy:74-198). */
public record ScreenRowInput(String select, String code, String description) {

    public ScreenRowInput {
        if (select.length() != 1 || code.length() != 2 || description.length() != 50) {
            throw new IllegalArgumentException("TRTSEL X(1), TRTTYP X(2), TRTYPD X(50)");
        }
    }
}
