package com.example.carddemo.poc.typelist.domain;

/**
 * The DFHBMSCA constants COTRTLIC moves into attribute bytes. DFHBMSCA is an IBM copybook that is not in the export,
 * so only the names are modelled; {@link #UNCHANGED} is the LOW-VALUES left by MOVE LOW-VALUES TO CTRTLIAO, which
 * keeps the map's own attribute.
 */
public enum FieldAttribute {
    UNCHANGED,
    /** Protected, MDT on. */
    DFHBMPRF,
    /** Protected. */
    DFHBMPRO,
    /** Unprotected, MDT on. */
    DFHBMFSE,
    /** Autoskip, MDT on. */
    DFHBMASF
}
