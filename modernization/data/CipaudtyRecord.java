package com.example.modernization.records;

/** DRAFT record generated from copybook CIPAUDTY.cpy (source of truth). */
public record CipaudtyRecord(
    int paAuthDate9c,  // PA-AUTH-DATE-9C PIC S9(05) @0+3
    int paAuthTime9c,  // PA-AUTH-TIME-9C PIC S9(09) @3+5
    String paAuthOrigDate,  // PA-AUTH-ORIG-DATE PIC X(06) @8+6
    String paAuthOrigTime,  // PA-AUTH-ORIG-TIME PIC X(06) @14+6
    String paCardNum,  // PA-CARD-NUM PIC X(16) @20+16
    String paAuthType,  // PA-AUTH-TYPE PIC X(04) @36+4
    String paCardExpiryDate,  // PA-CARD-EXPIRY-DATE PIC X(04) @40+4
    String paMessageType,  // PA-MESSAGE-TYPE PIC X(06) @44+6
    String paMessageSource,  // PA-MESSAGE-SOURCE PIC X(06) @50+6
    String paAuthIdCode,  // PA-AUTH-ID-CODE PIC X(06) @56+6
    String paAuthRespCode,  // PA-AUTH-RESP-CODE PIC X(02) @62+2
    String paAuthRespReason,  // PA-AUTH-RESP-REASON PIC X(04) @64+4
    int paProcessingCode,  // PA-PROCESSING-CODE PIC 9(06) @68+6
    java.math.BigDecimal paTransactionAmt,  // PA-TRANSACTION-AMT PIC S9(10)V99 @74+7
    java.math.BigDecimal paApprovedAmt,  // PA-APPROVED-AMT PIC S9(10)V99 @81+7
    String paMerchantCatagoryCode,  // PA-MERCHANT-CATAGORY-CODE PIC X(04) @88+4
    String paAcqrCountryCode,  // PA-ACQR-COUNTRY-CODE PIC X(03) @92+3
    int paPosEntryMode,  // PA-POS-ENTRY-MODE PIC 9(02) @95+2
    String paMerchantId,  // PA-MERCHANT-ID PIC X(15) @97+15
    String paMerchantName,  // PA-MERCHANT-NAME PIC X(22) @112+22
    String paMerchantCity,  // PA-MERCHANT-CITY PIC X(13) @134+13
    String paMerchantState,  // PA-MERCHANT-STATE PIC X(02) @147+2
    String paMerchantZip,  // PA-MERCHANT-ZIP PIC X(09) @149+9
    String paTransactionId,  // PA-TRANSACTION-ID PIC X(15) @158+15
    String paMatchStatus,  // PA-MATCH-STATUS PIC X(01) @173+1
    String paAuthFraud,  // PA-AUTH-FRAUD PIC X(01) @174+1
    String paFraudRptDate  // PA-FRAUD-RPT-DATE PIC X(08) @175+8
) {}
