package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * The SELECT of 9100-GET-TRANSACTION-TYPE (COTRTUPC.cbl:1475-1482): the SQLCA and, when a row was found, the host
 * variables DCL-TR-TYPE X(2) and DCL-TR-DESCRIPTION (VARCHAR(50): the text up to its length).
 */
public record TypeUpdateRow(TypeUpdateSqlResult sql, String type, String description) {

    public static TypeUpdateRow found(String type, String description) {
        return new TypeUpdateRow(TypeUpdateSqlResult.ok(), type, description);
    }

    public static TypeUpdateRow without(TypeUpdateSqlResult sql) {
        return new TypeUpdateRow(sql, "", "");
    }
}
