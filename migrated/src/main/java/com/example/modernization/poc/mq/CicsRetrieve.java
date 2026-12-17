package com.example.modernization.poc.mq;

/**
 * Result of EXEC CICS RETRIEVE INTO(MQTM) at task start. Only MQTM-QNAME is used by the programs;
 * the MQTM layout (CMQTML) is not in the export, so the caller passes the queue name already
 * extracted. {@code resp}/{@code resp2} are the CICS response codes for a failed retrieve.
 */
public record CicsRetrieve(boolean normal, int resp, int resp2, String triggerQueueName) {

    public static CicsRetrieve normal(String triggerQueueName) {
        return new CicsRetrieve(true, 0, 0, triggerQueueName);
    }

    public static CicsRetrieve failed(int resp, int resp2) {
        return new CicsRetrieve(false, resp, resp2, null);
    }
}
