package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;

/**
 * The result of OPEN CURSOR. When the open failed, {@link #cursor()} stands for the unopened cursor: Db2 answers
 * every FETCH and CLOSE on it with an error, which the program handles in its generic branch. The use case never
 * shows that error's code, because the open's message is already set (lines 1783, 2040), so the stand-in cursor
 * repeats the open's status rather than inventing an SQLCODE.
 */
public record TypeListOpened(TypeListSqlStatus status, TypeListCursor cursor) {

    public static TypeListOpened failed(TypeListSqlStatus status) {
        return new TypeListOpened(status, new Unopened(status));
    }

    private record Unopened(TypeListSqlStatus status) implements TypeListCursor {
        @Override
        public TypeListFetched fetch() {
            return TypeListFetched.failed(status);
        }

        @Override
        public TypeListSqlStatus close() {
            return status;
        }
    }
}
