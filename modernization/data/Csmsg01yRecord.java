package com.example.modernization.records;

/** DRAFT record generated from copybook CSMSG01Y.cpy (source of truth). */
public record Csmsg01yRecord(
    String ccdaMsgThankYou,  // CCDA-MSG-THANK-YOU PIC X(50) @0+50
    String ccdaMsgInvalidKey  // CCDA-MSG-INVALID-KEY PIC X(50) @50+50
) {}
