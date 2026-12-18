package com.example.carddemo.reference.latefee.domain;

import com.example.carddemo.platform.cobol.Money;

public record FeeAssessment(Invoice invoice, Money fee) {
}
