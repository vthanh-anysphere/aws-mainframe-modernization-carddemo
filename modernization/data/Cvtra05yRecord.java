package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA05Y.cpy (source of truth). */
public record Cvtra05yRecord(
    String tranId,  // TRAN-ID PIC X(16) @0+16
    String tranTypeCd,  // TRAN-TYPE-CD PIC X(02) @16+2
    int tranCatCd,  // TRAN-CAT-CD PIC 9(04) @18+4
    String tranSource,  // TRAN-SOURCE PIC X(10) @22+10
    String tranDesc,  // TRAN-DESC PIC X(100) @32+100
    java.math.BigDecimal tranAmt,  // TRAN-AMT PIC S9(09)V99 @132+11
    int tranMerchantId,  // TRAN-MERCHANT-ID PIC 9(09) @143+9
    String tranMerchantName,  // TRAN-MERCHANT-NAME PIC X(50) @152+50
    String tranMerchantCity,  // TRAN-MERCHANT-CITY PIC X(50) @202+50
    String tranMerchantZip,  // TRAN-MERCHANT-ZIP PIC X(10) @252+10
    String tranCardNum,  // TRAN-CARD-NUM PIC X(16) @262+16
    String tranOrigTs,  // TRAN-ORIG-TS PIC X(26) @278+26
    String tranProcTs  // TRAN-PROC-TS PIC X(26) @304+26
) {}
