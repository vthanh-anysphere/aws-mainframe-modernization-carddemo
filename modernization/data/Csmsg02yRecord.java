package com.example.modernization.records;

/** DRAFT record generated from copybook CSMSG02Y.cpy (source of truth). */
public record Csmsg02yRecord(
    String abendCode,  // ABEND-CODE PIC X(4) @0+4
    String abendCulprit,  // ABEND-CULPRIT PIC X(8) @4+8
    String abendReason,  // ABEND-REASON PIC X(50) @12+50
    String abendMsg  // ABEND-MSG PIC X(72) @62+72
) {}
