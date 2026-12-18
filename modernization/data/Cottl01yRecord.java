package com.example.modernization.records;

/** DRAFT record generated from copybook COTTL01Y.cpy (source of truth). */
public record Cottl01yRecord(
    String ccdaTitle01,  // CCDA-TITLE01 PIC X(40) @0+40
    String ccdaTitle02,  // CCDA-TITLE02 PIC X(40) @40+40
    String ccdaThankYou  // CCDA-THANK-YOU PIC X(40) @80+40
) {}
