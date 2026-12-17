package com.example.modernization.records;

/** DRAFT record generated from copybook CCPAURLY.cpy (source of truth). */
public record CcpaurlyRecord(
    String paRlCardNum,  // PA-RL-CARD-NUM PIC X(16) @0+16
    String paRlTransactionId,  // PA-RL-TRANSACTION-ID PIC X(15) @16+15
    String paRlAuthIdCode,  // PA-RL-AUTH-ID-CODE PIC X(06) @31+6
    String paRlAuthRespCode,  // PA-RL-AUTH-RESP-CODE PIC X(02) @37+2
    String paRlAuthRespReason,  // PA-RL-AUTH-RESP-REASON PIC X(04) @39+4
    String paRlApprovedAmt  // PA-RL-APPROVED-AMT PIC +9(10).99 @43+14
) {}
