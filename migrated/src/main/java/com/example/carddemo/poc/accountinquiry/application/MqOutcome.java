package com.example.carddemo.poc.accountinquiry.application;

/**
 * What an MQ call returned: whether the adapter judged it MQCC-OK and the completion and reason codes it carried.
 * The code values come from the queue manager through the adapter; CMQV is not in the export, so nothing here
 * names or assumes one.
 */
public record MqOutcome(boolean ok, int completionCode, int reasonCode) {

    public static MqOutcome succeeded(int completionCode, int reasonCode) {
        return new MqOutcome(true, completionCode, reasonCode);
    }

    public static MqOutcome failed(int completionCode, int reasonCode) {
        return new MqOutcome(false, completionCode, reasonCode);
    }
}
