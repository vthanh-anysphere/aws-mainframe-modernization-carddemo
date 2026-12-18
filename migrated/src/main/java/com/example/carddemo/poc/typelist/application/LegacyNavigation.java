package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.SessionArea;

/**
 * Facade over the programs that are still legacy: the admin menu COADM01C, or whichever program started this list.
 * PF3 hands control back through it; this slice does not reimplement the target.
 */
public interface LegacyNavigation {

    Handoff exitTo(String program, SessionArea commarea);
}
