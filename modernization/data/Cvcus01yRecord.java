package com.example.modernization.records;

/** DRAFT record generated from copybook CVCUS01Y.cpy (source of truth). */
public record Cvcus01yRecord(
    int custId,  // CUST-ID PIC 9(09) @0+9
    String custFirstName,  // CUST-FIRST-NAME PIC X(25) @9+25
    String custMiddleName,  // CUST-MIDDLE-NAME PIC X(25) @34+25
    String custLastName,  // CUST-LAST-NAME PIC X(25) @59+25
    String custAddrLine1,  // CUST-ADDR-LINE-1 PIC X(50) @84+50
    String custAddrLine2,  // CUST-ADDR-LINE-2 PIC X(50) @134+50
    String custAddrLine3,  // CUST-ADDR-LINE-3 PIC X(50) @184+50
    String custAddrStateCd,  // CUST-ADDR-STATE-CD PIC X(02) @234+2
    String custAddrCountryCd,  // CUST-ADDR-COUNTRY-CD PIC X(03) @236+3
    String custAddrZip,  // CUST-ADDR-ZIP PIC X(10) @239+10
    String custPhoneNum1,  // CUST-PHONE-NUM-1 PIC X(15) @249+15
    String custPhoneNum2,  // CUST-PHONE-NUM-2 PIC X(15) @264+15
    int custSsn,  // CUST-SSN PIC 9(09) @279+9
    String custGovtIssuedId,  // CUST-GOVT-ISSUED-ID PIC X(20) @288+20
    String custDobYyyyMmDd,  // CUST-DOB-YYYY-MM-DD PIC X(10) @308+10
    String custEftAccountId,  // CUST-EFT-ACCOUNT-ID PIC X(10) @318+10
    String custPriCardHolderInd,  // CUST-PRI-CARD-HOLDER-IND PIC X(01) @328+1
    int custFicoCreditScore  // CUST-FICO-CREDIT-SCORE PIC 9(03) @329+3
) {}
