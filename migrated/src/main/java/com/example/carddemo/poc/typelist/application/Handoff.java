package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.SessionArea;

/** EXEC CICS XCTL PROGRAM(program) COMMAREA(CARDDEMO-COMMAREA): control passes on with the 160-byte session. */
public record Handoff(String program, SessionArea commarea) {
}
