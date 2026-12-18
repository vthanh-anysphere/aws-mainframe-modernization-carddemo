package com.carddemo.modernization.reference.latefee.domain;

import com.carddemo.modernization.platform.cobol.Money;
import java.math.BigDecimal;

/**
 * The constants the legacy program kept in WORKING-STORAGE VALUE clauses, as typed configuration with the
 * same values (bound from {@code latefee.*} properties in the adapter).
 */
public record LateFeePolicy(BigDecimal monthlyRate, Money minimumFee, Money maximumFee, int graceDays) {

    public LateFeePolicy {
        if (minimumFee.compareTo(maximumFee) > 0) {
            throw new IllegalArgumentException("minimum fee " + minimumFee + " exceeds maximum " + maximumFee);
        }
        if (graceDays < 0) {
            throw new IllegalArgumentException("grace days must not be negative: " + graceDays);
        }
    }
}
