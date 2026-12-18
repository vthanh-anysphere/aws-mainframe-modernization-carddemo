package com.example.carddemo.poc.typelist.adapter.legacy;

import com.example.carddemo.poc.typelist.application.Handoff;
import com.example.carddemo.poc.typelist.application.TypeMaintenanceGateway;
import com.example.carddemo.poc.typelist.domain.SessionArea;

/** XCTL PROGRAM(LIT-ADDTPGM): COTRTUPC is not migrated in this slice, so control goes back to the legacy program. */
public final class CotrtupcGateway implements TypeMaintenanceGateway {

    /** LIT-ADDTPGM (COTRTLIC.cbl:50). */
    public static final String PROGRAM = "COTRTUPC";

    @Override
    public Handoff openAddScreen(SessionArea commarea) {
        return new Handoff(PROGRAM, commarea);
    }
}
