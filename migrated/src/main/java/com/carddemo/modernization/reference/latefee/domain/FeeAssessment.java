package com.carddemo.modernization.reference.latefee.domain;

import com.carddemo.modernization.platform.cobol.Money;

public record FeeAssessment(Invoice invoice, Money fee) {
}
