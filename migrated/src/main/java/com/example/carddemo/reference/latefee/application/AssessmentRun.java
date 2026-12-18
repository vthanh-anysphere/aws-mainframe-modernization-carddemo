package com.example.carddemo.reference.latefee.application;

import com.example.carddemo.reference.latefee.domain.ControlTotals;
import com.example.carddemo.reference.latefee.domain.FeeAssessment;
import java.util.List;

/** The result of one run, in input file order. */
public record AssessmentRun(List<FeeAssessment> assessments, ControlTotals totals) {

    public AssessmentRun {
        assessments = List.copyOf(assessments);
    }
}
