package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;

/** An open list cursor: FETCH ... INTO :DCL-TR-TYPE, :DCL-TR-DESCRIPTION and CLOSE. */
public interface TypeListCursor {

    TypeListFetched fetch();

    TypeListSqlStatus close();
}
