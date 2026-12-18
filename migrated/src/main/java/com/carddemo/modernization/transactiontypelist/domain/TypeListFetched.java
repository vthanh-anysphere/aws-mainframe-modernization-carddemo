package com.carddemo.modernization.transactiontypelist.domain;

/**
 * One FETCH of a list cursor: the SQLCODE and, when it is 0, the row INTO :DCL-TR-TYPE, :DCL-TR-DESCRIPTION.
 * On any other SQLCODE the row is {@link TypeListRow#SPACES}, the host structure after INITIALIZE (lines 1624, 1751).
 */
public record TypeListFetched(TypeListSqlStatus status, TypeListRow row) {

    public static TypeListFetched row(String code, String description) {
        return new TypeListFetched(TypeListSqlStatus.OK, TypeListRow.fetched(code, description));
    }

    public static TypeListFetched failed(TypeListSqlStatus status) {
        return new TypeListFetched(status, TypeListRow.SPACES);
    }
}
