package com.example.carddemo.poc.accountinquiry.application;

/** EXEC CICS RETRIEVE INTO(MQTM) (COACCT01.cbl:191-196). */
public sealed interface TriggerResult {

    /** DFHRESP(NORMAL): MQTM-QNAME, the queue the requests arrive on. */
    record Retrieved(String requestQueue) implements TriggerResult {
    }

    /** Any other RESP, with RESP and RESP2 as CICS returned them. */
    record Failed(int resp, int resp2) implements TriggerResult {
    }
}
