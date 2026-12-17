package com.example.modernization.poc.mq;

import java.util.List;

/**
 * How one task of COACCT01 / CODATE01 ended. {@code jobLog} holds the DISPLAY lines (MQ-ERR-DISPLAY
 * written when the error queue itself cannot be opened or written).
 */
public record RunResult(Ending ending, List<String> jobLog) {

    public enum Ending {
        /** EXEC CICS RETURN: normal task end, the unit of work is committed. */
        RETURN,
        /** Termination restarted more than {@link MqSettings#runawayTerminationLimit()} times; backed out. */
        RUNAWAY_ABEND
    }
}
