package com.carddemo.modernization.shared.domain;

import java.math.BigDecimal;

/**
 * ACCOUNT-RECORD of the ACCTDATA KSDS (app/cpy/CVACT01Y.cpy, RECLN 300). Amounts are PIC S9(10)V99 (scale 2);
 * dates and the other text fields are kept exactly as stored, trailing spaces included. FILLER is not carried.
 */
public record AccountRecord(
        long acctId,
        String activeStatus,
        BigDecimal currBal,
        BigDecimal creditLimit,
        BigDecimal cashCreditLimit,
        String openDate,
        String expiraionDate,
        String reissueDate,
        BigDecimal currCycCredit,
        BigDecimal currCycDebit,
        String addrZip,
        String groupId) {

    /** ACCT-ID PIC 9(11). */
    public static final long MAX_ACCT_ID = 99_999_999_999L;
}
