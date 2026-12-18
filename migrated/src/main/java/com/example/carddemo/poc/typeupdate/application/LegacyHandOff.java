package com.example.carddemo.poc.typeupdate.application;

import com.example.carddemo.poc.typeupdate.domain.CardDemoArea;

/** What the legacy side receives on XCTL: the program name (CDEMO-TO-PROGRAM) and the 160-byte CardDemo area. */
public record LegacyHandOff(String program, CardDemoArea commarea) {
}
