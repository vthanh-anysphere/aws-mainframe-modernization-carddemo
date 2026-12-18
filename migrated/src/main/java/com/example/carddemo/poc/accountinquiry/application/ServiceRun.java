package com.example.carddemo.poc.accountinquiry.application;

import java.util.List;

/**
 * How one CDRA task ended. {@code displayed} holds the MQ-ERR-DISPLAY lines the program DISPLAYs when the error
 * queue itself cannot be used; {@code messagesCounted} is MQ-MSG-COUNT, which the legacy program never reports.
 */
public record ServiceRun(Ending ending, List<String> displayed, long messagesCounted) {

    public enum Ending {
        /** The wait for a request ended with no message (NO-MORE-MSGS), then 8000-TERMINATION. */
        NO_MORE_MESSAGES,
        /** An error path performed 8000-TERMINATION. */
        STOPPED_ON_ERROR
    }

    public ServiceRun {
        displayed = List.copyOf(displayed);
    }
}
