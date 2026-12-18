package com.example.carddemo.poc.typelist.domain;

/**
 * The DFHBMSCA constants COTRTLIC moves into colour bytes, by name only (the copybook is not in the export).
 * {@link #DFHBMDAR} is an attribute constant (dark) that 2100-SCREEN-INIT moves into the info line's colour byte
 * (COTRTLIC.cbl:1322); it is kept as written.
 */
public enum FieldColor {
    UNCHANGED,
    DFHRED,
    DFHBLUE,
    DFHNEUTR,
    DFHBMDAR
}
