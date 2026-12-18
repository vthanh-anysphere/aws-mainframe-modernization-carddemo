package com.carddemo.modernization.transactiontypelist.domain;

/** SELECT COUNT(1) INTO :WS-RECORDS-COUNT (9100-CHECK-FILTERS, COTRTLIC.cbl:1801-1836). */
public record TypeListCount(TypeListSqlStatus status, int count) {

    public static TypeListCount of(int count) {
        return new TypeListCount(TypeListSqlStatus.OK, count);
    }

    public static TypeListCount failed(TypeListSqlStatus status) {
        return new TypeListCount(status, 0);
    }
}
