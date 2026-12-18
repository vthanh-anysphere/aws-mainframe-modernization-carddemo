package com.carddemo.modernization.reference.latefee.application;

import com.carddemo.modernization.reference.latefee.domain.ControlTotals;
import com.carddemo.modernization.reference.latefee.domain.FeeAssessment;
import com.carddemo.modernization.reference.latefee.domain.Invoice;
import com.carddemo.modernization.reference.latefee.domain.LateFeeCalculator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The use case behind the batch job. It keeps the legacy order of operations (read, decide, accumulate, in file
 * order) without mirroring its paragraphs: no shared mutable state, every value flows through parameters.
 */
public final class AssessLateFees {

    private final LateFeeCalculator calculator;

    public AssessLateFees(LateFeeCalculator calculator) {
        this.calculator = calculator;
    }

    public AssessmentRun run(List<Invoice> invoicesInFileOrder, LocalDate runDate) {
        List<FeeAssessment> assessed = new ArrayList<>();
        ControlTotals totals = ControlTotals.empty();
        for (Invoice invoice : invoicesInFileOrder) {
            totals = totals.read();
            Optional<FeeAssessment> fee = calculator.feeFor(invoice, runDate).map(f -> new FeeAssessment(invoice, f));
            if (fee.isPresent()) {
                assessed.add(fee.get());
                totals = totals.assessed(fee.get().fee());
            }
        }
        return new AssessmentRun(assessed, totals);
    }
}
