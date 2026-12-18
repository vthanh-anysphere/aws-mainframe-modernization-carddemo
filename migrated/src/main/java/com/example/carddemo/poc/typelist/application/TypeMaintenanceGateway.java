package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.SessionArea;

/** Port to the transaction-type add/update screen COTRTUPC, which PF2 transfers to. */
public interface TypeMaintenanceGateway {

    Handoff openAddScreen(SessionArea commarea);
}
