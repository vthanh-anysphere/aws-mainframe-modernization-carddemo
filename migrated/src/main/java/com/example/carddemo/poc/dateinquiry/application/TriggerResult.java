package com.example.carddemo.poc.dateinquiry.application;

/** EXEC CICS RETRIEVE INTO(MQTM) (CODATE01.cbl:140-145). */
public sealed interface TriggerResult {

    /** DFHRESP(NORMAL): MQTM-QNAME, the queue the requests arrive on. */
    record Retrieved(String requestQueue) implements TriggerResult {
    }

    /** Any other RESP, with RESP and RESP2 as CICS returned them. */
    record Failed(int resp, int resp2) implements TriggerResult {
    }
}
