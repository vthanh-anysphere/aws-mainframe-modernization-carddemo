package com.carddemo.modernization.transactiontypelist.domain;

/**
 * The colour byte COTRTLIC moves into a map field. {@link #MAP_DEFAULT} is LOW-VALUES (the map's COLOR applies).
 * {@link #DARK_ATTRIBUTE} is DFHBMDAR, an attribute constant the program moves into the colour byte of the
 * information line (COTRTLIC.cbl:1322); it is kept as the legacy value rather than interpreted.
 */
public enum TypeListColor {
    MAP_DEFAULT("LOW-VALUES"),
    RED("DFHRED"),
    NEUTRAL("DFHNEUTR"),
    BLUE("DFHBLUE"),
    DARK_ATTRIBUTE("DFHBMDAR");

    private final String cicsName;

    TypeListColor(String cicsName) {
        this.cicsName = cicsName;
    }

    public String cicsName() {
        return cicsName;
    }
}
