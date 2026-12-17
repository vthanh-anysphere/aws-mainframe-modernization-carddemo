package com.example.modernization.records;

/** DRAFT record generated from copybook COSTM01.CPY (source of truth). */
public record Costm01Record(
    String trnxCardNum,  // TRNX-CARD-NUM PIC X(16) @0+16
    String trnxId,  // TRNX-ID PIC X(16) @16+16
    String trnxTypeCd,  // TRNX-TYPE-CD PIC X(02) @32+2
    int trnxCatCd,  // TRNX-CAT-CD PIC 9(04) @34+4
    String trnxSource,  // TRNX-SOURCE PIC X(10) @38+10
    String trnxDesc,  // TRNX-DESC PIC X(100) @48+100
    java.math.BigDecimal trnxAmt,  // TRNX-AMT PIC S9(09)V99 @148+11
    int trnxMerchantId,  // TRNX-MERCHANT-ID PIC 9(09) @159+9
    String trnxMerchantName,  // TRNX-MERCHANT-NAME PIC X(50) @168+50
    String trnxMerchantCity,  // TRNX-MERCHANT-CITY PIC X(50) @218+50
    String trnxMerchantZip,  // TRNX-MERCHANT-ZIP PIC X(10) @268+10
    String trnxOrigTs,  // TRNX-ORIG-TS PIC X(26) @278+26
    String trnxProcTs  // TRNX-PROC-TS PIC X(26) @304+26
) {}
