package com.carddemo.modernization.reference.settlement.application;

import java.math.BigDecimal;

/**
 * The input half of the transaction's COMMAREA, field for field: a 4-character function code and the keys.
 * Function codes: AUTH, STTL, RVSL, RJCT.
 */
public record SettlementRequest(String function, String paymentId, String accountId, BigDecimal amount) {
}
