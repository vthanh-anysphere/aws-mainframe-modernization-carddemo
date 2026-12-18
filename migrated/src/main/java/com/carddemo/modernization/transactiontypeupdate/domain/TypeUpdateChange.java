package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * WS-DATACHANGED-FLAG (COTRTUPC.cbl:78-80): NO-CHANGES-FOUND '0', CHANGE-HAS-OCCURRED '1'. {@link #UNSET} is the
 * space INITIALIZE leaves.
 */
public enum TypeUpdateChange {
    UNSET, NO_CHANGES_FOUND, CHANGE_HAS_OCCURRED
}
