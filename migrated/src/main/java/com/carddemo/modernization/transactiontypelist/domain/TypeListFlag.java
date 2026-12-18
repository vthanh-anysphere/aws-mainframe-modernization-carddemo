package com.carddemo.modernization.transactiontypelist.domain;

/**
 * A one-byte flag whose 88-levels use LOW-VALUES and 'Y' (for example WS-CA-DELETE-FLAG, WS-CA-NEXT-PAGE-IND,
 * WS-TYPEFILTER-CHANGED; COTRTLIC.cbl:111-116, 408-418). INITIALIZE sets such a byte to a space, which matches
 * neither 88-level: {@link #SPACES} keeps that third state because the program tests both values.
 */
public enum TypeListFlag {
    LOW_VALUES, SPACES, YES
}
