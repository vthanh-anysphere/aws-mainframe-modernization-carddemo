package com.example.modernization.reference.latefee.domain;

import com.example.modernization.platform.cobol.Money;

public record FeeAssessment(Invoice invoice, Money fee) {
}
