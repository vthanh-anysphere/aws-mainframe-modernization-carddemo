package com.example.modernization.poc.coacct01;

/**
 * Outcome of {@code EXEC CICS RETRIEVE INTO(MQTM)}: the CICS RESP/RESP2 codes and MQTM-QNAME (X(48)),
 * the queue whose trigger started the transaction.
 */
public record CicsTrigger(int resp, int resp2, String queueName) {

    public static final int DFHRESP_NORMAL = 0;

    public static CicsTrigger of(String queueName) {
        return new CicsTrigger(DFHRESP_NORMAL, 0, queueName);
    }

    public static CicsTrigger failed(int resp, int resp2) {
        return new CicsTrigger(resp, resp2, null);
    }

    public boolean normal() {
        return resp == DFHRESP_NORMAL;
    }
}
