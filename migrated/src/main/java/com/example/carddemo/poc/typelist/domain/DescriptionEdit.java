package com.example.carddemo.poc.typelist.domain;

/**
 * WS-ARRAY-DESCRIPTION-FLGS (COTRTLIC.cbl:133-137): valid is LOW-VALUES or a space (so also the INITIALIZE value),
 * '0' not ok, 'B' blank.
 */
public enum DescriptionEdit {
    VALID, NOT_OK, BLANK
}
