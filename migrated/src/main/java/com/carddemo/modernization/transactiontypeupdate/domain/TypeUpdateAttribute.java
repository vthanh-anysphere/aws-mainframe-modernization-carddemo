package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * The attribute byte COTRTUPC moves into a map field, named after the IBM DFHBMSCA constant it uses. The constants'
 * byte values are not in the export, so the target keeps the names; {@link #MAP_DEFAULT} is LOW-VALUES (nothing
 * moved), for which BMS sends the attribute declared in COTRTUP.bms.
 */
public enum TypeUpdateAttribute {
    MAP_DEFAULT,
    /** DFHBMPRF: protected, modified data tag on (the field is returned on the next key press). */
    PROTECTED_FSET,
    /** DFHBMFSE: unprotected, modified data tag on. */
    UNPROTECTED_FSET,
    /** DFHBMASB: autoskip, bright. */
    AUTOSKIP_BRIGHT,
    /** DFHBMDAR: dark. */
    DARK
}
