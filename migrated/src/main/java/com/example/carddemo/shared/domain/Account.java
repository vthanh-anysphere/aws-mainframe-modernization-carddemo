package com.example.carddemo.shared.domain;

import com.example.carddemo.platform.cobol.Money;
import com.example.carddemo.platform.cobol.PicNumber;

/**
 * ACCOUNT-RECORD (app/cpy/CVACT01Y.cpy, 300 bytes), the record of VSAM KSDS AWS.M2.CARDDEMO.ACCTDATA.VSAM.KSDS.
 * Dates stay PIC X(10) text: the file holds them as entered and no program of the poc scope parses them.
 */
public record Account(
        long id,
        String activeStatus,
        Money currentBalance,
        Money creditLimit,
        Money cashCreditLimit,
        String openDate,
        String expirationDate,
        String reissueDate,
        Money currentCycleCredit,
        Money currentCycleDebit,
        String addressZip,
        String groupId) {

    /** PIC 9(11). */
    public static final long MAX_ID = 99_999_999_999L;
    /** PIC S9(10)V99, the picture of every amount in the record. */
    public static final PicNumber AMOUNT = PicNumber.of("S9(10)V99");

    public Account {
        if (id < 0 || id > MAX_ID) {
            throw new IllegalArgumentException("ACCT-ID is PIC 9(11): " + id);
        }
    }
}
