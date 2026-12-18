package com.carddemo.modernization.reference.latefee.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Pure domain logic: no I/O, no clock, no framework. The run date is a parameter because the legacy job reads
 * it from a control card, and parity runs pin it.
 */
public final class LateFeeCalculator {

    /** {@code PIC S9(5)V99}. */
    public static final PicNumber FEE = PicNumber.of("S9(5)V99");

    private final LateFeePolicy policy;

    public LateFeeCalculator(LateFeePolicy policy) {
        this.policy = policy;
    }

    @BusinessRule("REF-LATEFEE-001")
    public boolean isAssessable(Invoice invoice, LocalDate runDate) {
        return invoice.status() == InvoiceStatus.OPEN
                && invoice.openBalance().amount().signum() > 0
                && ChronoUnit.DAYS.between(invoice.dueDate(), runDate) > policy.graceDays();
    }

    @BusinessRule({"REF-LATEFEE-002", "REF-LATEFEE-003"})
    public Optional<Money> feeFor(Invoice invoice, LocalDate runDate) {
        if (!isAssessable(invoice, runDate)) {
            return Optional.empty();
        }
        Money raw = FEE.store(invoice.openBalance().amount().multiply(policy.monthlyRate()), CobolRounding.NEAREST_AWAY_FROM_ZERO);
        Money clamped = raw.max(policy.minimumFee().moveTo(FEE)).min(policy.maximumFee().moveTo(FEE));
        return Optional.of(clamped);
    }
}
