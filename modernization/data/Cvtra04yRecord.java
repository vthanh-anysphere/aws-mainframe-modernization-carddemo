package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA04Y.cpy (source of truth). */
public record Cvtra04yRecord(
    String tranTypeCd,  // TRAN-TYPE-CD PIC X(02) @0+2
    int tranCatCd,  // TRAN-CAT-CD PIC 9(04) @2+4
    String tranCatTypeDesc  // TRAN-CAT-TYPE-DESC PIC X(50) @6+50
) {}
