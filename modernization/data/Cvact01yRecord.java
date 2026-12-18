package com.example.modernization.records;

/** DRAFT record generated from copybook CVACT01Y.cpy (source of truth). */
public record Cvact01yRecord(
    long acctId,  // ACCT-ID PIC 9(11) @0+11
    String acctActiveStatus,  // ACCT-ACTIVE-STATUS PIC X(01) @11+1
    java.math.BigDecimal acctCurrBal,  // ACCT-CURR-BAL PIC S9(10)V99 @12+12
    java.math.BigDecimal acctCreditLimit,  // ACCT-CREDIT-LIMIT PIC S9(10)V99 @24+12
    java.math.BigDecimal acctCashCreditLimit,  // ACCT-CASH-CREDIT-LIMIT PIC S9(10)V99 @36+12
    String acctOpenDate,  // ACCT-OPEN-DATE PIC X(10) @48+10
    String acctExpiraionDate,  // ACCT-EXPIRAION-DATE PIC X(10) @58+10
    String acctReissueDate,  // ACCT-REISSUE-DATE PIC X(10) @68+10
    java.math.BigDecimal acctCurrCycCredit,  // ACCT-CURR-CYC-CREDIT PIC S9(10)V99 @78+12
    java.math.BigDecimal acctCurrCycDebit,  // ACCT-CURR-CYC-DEBIT PIC S9(10)V99 @90+12
    String acctAddrZip,  // ACCT-ADDR-ZIP PIC X(10) @102+10
    String acctGroupId  // ACCT-GROUP-ID PIC X(10) @112+10
) {}
