package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA02Y.cpy (source of truth). */
public record Cvtra02yRecord(
    String disAcctGroupId,  // DIS-ACCT-GROUP-ID PIC X(10) @0+10
    String disTranTypeCd,  // DIS-TRAN-TYPE-CD PIC X(02) @10+2
    int disTranCatCd,  // DIS-TRAN-CAT-CD PIC 9(04) @12+4
    java.math.BigDecimal disIntRate  // DIS-INT-RATE PIC S9(04)V99 @16+6
) {}
