package com.example.modernization.shared.record;

import java.math.BigDecimal;

/** ACCOUNT-RECORD (app/cpy/CVACT01Y.cpy:4-17), 300 bytes on file; FILLER X(178) is not kept. */
public record AccountRecord(
        long acctId,
        String acctActiveStatus,
        BigDecimal acctCurrBal,
        BigDecimal acctCreditLimit,
        BigDecimal acctCashCreditLimit,
        String acctOpenDate,
        String acctExpirationDate,
        String acctReissueDate,
        BigDecimal acctCurrCycCredit,
        BigDecimal acctCurrCycDebit,
        String acctAddrZip,
        String acctGroupId) {
}
