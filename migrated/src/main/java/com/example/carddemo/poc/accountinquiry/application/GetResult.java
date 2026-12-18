package com.example.carddemo.poc.accountinquiry.application;

/** The three outcomes 3000-GET-REQUEST tells apart (COACCT01.cbl:363-387). */
public sealed interface GetResult {

    /** MQCC-OK: a message and the codes of the call. */
    record Received(RequestMessage message, MqOutcome outcome) implements GetResult {
    }

    /** The wait ended with reason MQRC-NO-MSG-AVAILABLE; the adapter decides that, the codes are not kept. */
    record NoMessage() implements GetResult {
    }

    /** Any other completion. */
    record Failed(MqOutcome outcome) implements GetResult {
    }
}
