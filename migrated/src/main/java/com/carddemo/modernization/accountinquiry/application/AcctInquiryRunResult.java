package com.carddemo.modernization.accountinquiry.application;

/**
 * How a run ended. {@code messageCount} is MQ-MSG-COUNT, which the legacy adds to but never reports
 * (BR-COACCT01-021); it is returned here only so tests can observe it.
 */
public record AcctInquiryRunResult(Ending ending, long messageCount) {

    public enum Ending {
        /** A read found no message within the wait interval. */
        NO_MORE_MESSAGES,
        /** An error path performed 8000-TERMINATION. */
        ERROR
    }
}
