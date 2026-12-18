package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * The one-byte edit flags of COTRTUPC: WS-EDIT-TTYP-FLAG and WS-EDIT-DESC-FLAGS (COTRTUPC.cbl:94-103, values
 * LOW-VALUES valid, '0' not ok, 'B' blank). {@link #UNSET} is the space INITIALIZE WS-MISC-STORAGE leaves, for which
 * no 88 is true.
 */
public enum TypeUpdateFlag {
    UNSET, VALID, NOT_OK, BLANK
}
