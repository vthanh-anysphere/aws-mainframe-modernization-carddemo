package com.example.modernization.shared.record;

import com.example.modernization.shared.cobol.Pic;
import java.math.BigDecimal;

/**
 * CVACT01Y ACCOUNT-RECORD (app/cpy/CVACT01Y.cpy:4-18), 300 bytes; the 178-byte FILLER is not carried.
 * Field names follow the PostgreSQL columns in V1__shared_account.sql.
 */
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

    public static final int RECORD_LENGTH = 300;

    /** Decodes one fixed-width record using the CVACT01Y byte offsets. */
    public static AccountRecord fromFixed(String rec) {
        String r = Pic.x(rec, RECORD_LENGTH);
        return new AccountRecord(
                Long.parseLong(r.substring(0, 11)),
                r.substring(11, 12),
                Pic.decodeSignedZoned(r.substring(12, 24), 2),
                Pic.decodeSignedZoned(r.substring(24, 36), 2),
                Pic.decodeSignedZoned(r.substring(36, 48), 2),
                r.substring(48, 58),
                r.substring(58, 68),
                r.substring(68, 78),
                Pic.decodeSignedZoned(r.substring(78, 90), 2),
                Pic.decodeSignedZoned(r.substring(90, 102), 2),
                r.substring(102, 112),
                r.substring(112, 122));
    }
}
