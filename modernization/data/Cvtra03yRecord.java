package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA03Y.cpy (source of truth). */
public record Cvtra03yRecord(
    String tranType,  // TRAN-TYPE PIC X(02) @0+2
    String tranTypeDesc  // TRAN-TYPE-DESC PIC X(50) @2+50
) {}
