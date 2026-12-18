package com.carddemo.modernization.transactiontypelist.domain;

/**
 * The attribute byte COTRTLIC moves into a map field (DFHBMSCA constants). {@link #MAP_DEFAULT} is LOW-VALUES:
 * the program left the byte alone after MOVE LOW-VALUES TO CTRTLIAO, so the BMS map's own ATTRB applies.
 */
public enum TypeListAttribute {
    MAP_DEFAULT("LOW-VALUES"),
    /** Protected. */
    PROTECTED("DFHBMPRO"),
    /** Protected, modified data tag on. */
    PROTECTED_MDT("DFHBMPRF"),
    /** Unprotected, modified data tag on. */
    UNPROTECTED_MDT("DFHBMFSE"),
    /** Autoskip, modified data tag on. */
    AUTOSKIP_MDT("DFHBMASF");

    private final String cicsName;

    TypeListAttribute(String cicsName) {
        this.cicsName = cicsName;
    }

    public String cicsName() {
        return cicsName;
    }
}
