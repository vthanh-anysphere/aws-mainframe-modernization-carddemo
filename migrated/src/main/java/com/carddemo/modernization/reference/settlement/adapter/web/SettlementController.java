package com.carddemo.modernization.reference.settlement.adapter.web;

import com.carddemo.modernization.reference.settlement.adapter.SettlementConfiguration;
import com.carddemo.modernization.reference.settlement.application.SettleTransaction;
import com.carddemo.modernization.reference.settlement.application.SettlementReply;
import com.carddemo.modernization.reference.settlement.application.SettlementRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** REST facade over the transaction; the request and reply bodies are the COMMAREA halves, unchanged. */
@Profile(SettlementConfiguration.PROFILE)
@RestController
public class SettlementController {

    private final SettleTransaction transaction;

    public SettlementController(SettleTransaction transaction) {
        this.transaction = transaction;
    }

    @PostMapping("/settlements")
    public SettlementReply settle(@RequestBody SettlementRequest request) {
        return transaction.handle(request);
    }
}
