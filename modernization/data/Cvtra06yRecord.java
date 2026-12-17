package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA06Y.cpy (source of truth). */
public record Cvtra06yRecord(
    String dalytranId,  // DALYTRAN-ID PIC X(16) @0+16
    String dalytranTypeCd,  // DALYTRAN-TYPE-CD PIC X(02) @16+2
    int dalytranCatCd,  // DALYTRAN-CAT-CD PIC 9(04) @18+4
    String dalytranSource,  // DALYTRAN-SOURCE PIC X(10) @22+10
    String dalytranDesc,  // DALYTRAN-DESC PIC X(100) @32+100
    java.math.BigDecimal dalytranAmt,  // DALYTRAN-AMT PIC S9(09)V99 @132+11
    int dalytranMerchantId,  // DALYTRAN-MERCHANT-ID PIC 9(09) @143+9
    String dalytranMerchantName,  // DALYTRAN-MERCHANT-NAME PIC X(50) @152+50
    String dalytranMerchantCity,  // DALYTRAN-MERCHANT-CITY PIC X(50) @202+50
    String dalytranMerchantZip,  // DALYTRAN-MERCHANT-ZIP PIC X(10) @252+10
    String dalytranCardNum,  // DALYTRAN-CARD-NUM PIC X(16) @262+16
    String dalytranOrigTs,  // DALYTRAN-ORIG-TS PIC X(26) @278+26
    String dalytranProcTs  // DALYTRAN-PROC-TS PIC X(26) @304+26
) {}
