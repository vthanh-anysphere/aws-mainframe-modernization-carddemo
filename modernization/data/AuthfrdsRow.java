package com.example.modernization.records;

/** DRAFT row of Db2 table CARDDEMO.AUTHFRDS, generated from app/app-authorization-ims-db2-mq/ddl/AUTHFRDS.ddl (source of truth). */
public record AuthfrdsRow(
    String cardNum,  // CARD_NUM CHAR(16)
    java.time.LocalDateTime authTs,  // AUTH_TS TIMESTAMP
    String authType,  // AUTH_TYPE CHAR(4)
    String cardExpiryDate,  // CARD_EXPIRY_DATE CHAR(4)
    String messageType,  // MESSAGE_TYPE CHAR(6)
    String messageSource,  // MESSAGE_SOURCE CHAR(6)
    String authIdCode,  // AUTH_ID_CODE CHAR(6)
    String authRespCode,  // AUTH_RESP_CODE CHAR(2)
    String authRespReason,  // AUTH_RESP_REASON CHAR(4)
    String processingCode,  // PROCESSING_CODE CHAR(6)
    java.math.BigDecimal transactionAmt,  // TRANSACTION_AMT DECIMAL(12,2)
    java.math.BigDecimal approvedAmt,  // APPROVED_AMT DECIMAL(12,2)
    String merchantCatagoryCode,  // MERCHANT_CATAGORY_CODE CHAR(4)
    String acqrCountryCode,  // ACQR_COUNTRY_CODE CHAR(3)
    short posEntryMode,  // POS_ENTRY_MODE SMALLINT
    String merchantId,  // MERCHANT_ID CHAR(15)
    String merchantName,  // MERCHANT_NAME VARCHAR(22)
    String merchantCity,  // MERCHANT_CITY CHAR(13)
    String merchantState,  // MERCHANT_STATE CHAR(02)
    String merchantZip,  // MERCHANT_ZIP CHAR(09)
    String transactionId,  // TRANSACTION_ID CHAR(15)
    String matchStatus,  // MATCH_STATUS CHAR(1)
    String authFraud,  // AUTH_FRAUD CHAR(1)
    java.time.LocalDate fraudRptDate,  // FRAUD_RPT_DATE DATE
    java.math.BigDecimal acctId,  // ACCT_ID DECIMAL(11)
    java.math.BigDecimal custId  // CUST_ID DECIMAL(9)
) {}
