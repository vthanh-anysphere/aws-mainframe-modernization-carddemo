package com.example.carddemo.poc.typeupdate.adapter.legacy;

import com.example.carddemo.poc.typeupdate.application.LegacyHandOff;
import com.example.carddemo.poc.typeupdate.application.LegacyProgramFacade;
import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;

/**
 * The facade edge COTRTUPC -> COADM01C of scope POC (SCOPE.md, COTRTUPC.cbl:457). COADM01C stays on the mainframe,
 * so the transfer is handed back to the caller of this service, which starts the named program with the 160-byte
 * CardDemo area in the legacy region. Nothing is translated or dropped.
 */
public final class XctlHandOffFacade implements LegacyProgramFacade {

    @Override
    public LegacyHandOff transferControl(String program, CardDemoArea commarea) {
        return new LegacyHandOff(program, commarea);
    }
}
