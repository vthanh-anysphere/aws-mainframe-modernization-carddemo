package com.carddemo.modernization.reference.latefee.domain;

import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;

/** The trailer counts and hash total the legacy job prints; reconciliation compares them field by field. */
public record ControlTotals(long recordsRead, long invoicesAssessed, Money totalFees) {

    /** {@code PIC S9(9)V99}: the accumulator wraps silently on overflow, exactly like the legacy field. */
    public static final PicNumber TOTAL = PicNumber.of("S9(9)V99");

    public static ControlTotals empty() {
        return new ControlTotals(0, 0, Money.zero(TOTAL));
    }

    public ControlTotals read() {
        return new ControlTotals(recordsRead + 1, invoicesAssessed, totalFees);
    }

    public ControlTotals assessed(Money fee) {
        return new ControlTotals(recordsRead, invoicesAssessed + 1, totalFees.add(fee, CobolRounding.TRUNCATION));
    }
}
