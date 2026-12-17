package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA01Y.cpy (source of truth). */
public record Cvtra01yRecord(
    long trancatAcctId,  // TRANCAT-ACCT-ID PIC 9(11) @0+11
    String trancatTypeCd,  // TRANCAT-TYPE-CD PIC X(02) @11+2
    int trancatCd,  // TRANCAT-CD PIC 9(04) @13+4
    java.math.BigDecimal tranCatBal  // TRAN-CAT-BAL PIC S9(09)V99 @17+11
) {}
