package com.example.modernization.facade;

import com.example.modernization.shared.record.CardDemoCommArea;

/**
 * Navigation to a CICS program that stays on the legacy system (scope poc boundary items
 * navigation:COTRTLIC->COADM01C and navigation:COTRTUPC->COADM01C, decision {@code facade}).
 * The production adapter starts the legacy transaction with the COMMAREA; it is not part of the POC.
 */
public interface LegacyNavigation {
    void transferTo(String program, String transactionId, CardDemoCommArea commarea);
}
