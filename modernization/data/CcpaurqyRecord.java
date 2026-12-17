package com.example.modernization.records;

/** DRAFT record generated from copybook CCPAURQY.cpy (source of truth). */
public record CcpaurqyRecord(
    String paRqAuthDate,  // PA-RQ-AUTH-DATE PIC X(06) @0+6
    String paRqAuthTime,  // PA-RQ-AUTH-TIME PIC X(06) @6+6
    String paRqCardNum,  // PA-RQ-CARD-NUM PIC X(16) @12+16
    String paRqAuthType,  // PA-RQ-AUTH-TYPE PIC X(04) @28+4
    String paRqCardExpiryDate,  // PA-RQ-CARD-EXPIRY-DATE PIC X(04) @32+4
    String paRqMessageType,  // PA-RQ-MESSAGE-TYPE PIC X(06) @36+6
    String paRqMessageSource,  // PA-RQ-MESSAGE-SOURCE PIC X(06) @42+6
    int paRqProcessingCode,  // PA-RQ-PROCESSING-CODE PIC 9(06) @48+6
    String paRqTransactionAmt,  // PA-RQ-TRANSACTION-AMT PIC +9(10).99 @54+14
    String paRqMerchantCatagoryCode,  // PA-RQ-MERCHANT-CATAGORY-CODE PIC X(04) @68+4
    String paRqAcqrCountryCode,  // PA-RQ-ACQR-COUNTRY-CODE PIC X(03) @72+3
    int paRqPosEntryMode,  // PA-RQ-POS-ENTRY-MODE PIC 9(02) @75+2
    String paRqMerchantId,  // PA-RQ-MERCHANT-ID PIC X(15) @77+15
    String paRqMerchantName,  // PA-RQ-MERCHANT-NAME PIC X(22) @92+22
    String paRqMerchantCity,  // PA-RQ-MERCHANT-CITY PIC X(13) @114+13
    String paRqMerchantState,  // PA-RQ-MERCHANT-STATE PIC X(02) @127+2
    String paRqMerchantZip,  // PA-RQ-MERCHANT-ZIP PIC X(09) @129+9
    String paRqTransactionId  // PA-RQ-TRANSACTION-ID PIC X(15) @138+15
) {}
