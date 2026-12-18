package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;

/**
 * The boundary to programs that are not migrated: EXEC CICS XCTL PROGRAM(...) COMMAREA(CARDDEMO-COMMAREA)
 * (COTRTUPC.cbl:457-460). In scope POC the only target is the admin menu COADM01C or whichever caller the
 * COMMAREA names; the adapter hands the CardDemo area to the legacy side unchanged.
 */
public interface LegacyProgramFacade {

    LegacyHandOff transferControl(String program, CardDemoArea commarea);
}
