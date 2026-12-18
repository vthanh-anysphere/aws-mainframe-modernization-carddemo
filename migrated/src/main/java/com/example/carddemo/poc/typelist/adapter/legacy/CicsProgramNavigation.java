package com.example.carddemo.poc.typelist.adapter.legacy;

import com.example.carddemo.poc.typelist.application.Handoff;
import com.example.carddemo.poc.typelist.application.LegacyNavigation;
import com.example.carddemo.poc.typelist.domain.SessionArea;

/**
 * The menu and calling programs stay on CICS: the handoff names the program and carries the COMMAREA for the
 * front end (or a CICS bridge) to issue the XCTL.
 */
public final class CicsProgramNavigation implements LegacyNavigation {

    @Override
    public Handoff exitTo(String program, SessionArea commarea) {
        return new Handoff(program, commarea);
    }
}
