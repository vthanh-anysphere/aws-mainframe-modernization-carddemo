package com.example.modernization.records;

/** DRAFT record generated from copybook CIPAUSMY.cpy (source of truth). */
public record CipausmyRecord(
    long paAcctId,  // PA-ACCT-ID PIC S9(11) @0+6
    int paCustId,  // PA-CUST-ID PIC 9(09) @6+9
    String paAuthStatus,  // PA-AUTH-STATUS PIC X(01) @15+1
    String paAccountStatus,  // PA-ACCOUNT-STATUS PIC X(02) @16+2
    java.math.BigDecimal paCreditLimit,  // PA-CREDIT-LIMIT PIC S9(09)V99 @26+6
    java.math.BigDecimal paCashLimit,  // PA-CASH-LIMIT PIC S9(09)V99 @32+6
    java.math.BigDecimal paCreditBalance,  // PA-CREDIT-BALANCE PIC S9(09)V99 @38+6
    java.math.BigDecimal paCashBalance,  // PA-CASH-BALANCE PIC S9(09)V99 @44+6
    short paApprovedAuthCnt,  // PA-APPROVED-AUTH-CNT PIC S9(04) @50+2
    short paDeclinedAuthCnt,  // PA-DECLINED-AUTH-CNT PIC S9(04) @52+2
    java.math.BigDecimal paApprovedAuthAmt,  // PA-APPROVED-AUTH-AMT PIC S9(09)V99 @54+6
    java.math.BigDecimal paDeclinedAuthAmt  // PA-DECLINED-AUTH-AMT PIC S9(09)V99 @60+6
) {}
