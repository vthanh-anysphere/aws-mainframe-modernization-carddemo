package com.carddemo.modernization.reference.settlement.application;

import java.math.BigDecimal;

/** The output half of the COMMAREA: return code, payment state and the account balances after the call. */
public record SettlementReply(String returnCode, String paymentState, BigDecimal ledgerBalance, BigDecimal heldAmount) {
}
