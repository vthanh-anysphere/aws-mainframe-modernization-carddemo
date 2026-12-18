package com.example.carddemo.poc.dateinquiry.adapter.clock;

import com.example.carddemo.poc.dateinquiry.application.CicsClock;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * ASKTIME and FORMATTIME's conversion to local time. The CICS region's time zone is not in the export, so the zone
 * is the one of the {@link Clock} the wiring passes (open question in MIGRATION_NOTES.md).
 */
public final class SystemCicsClock implements CicsClock {

    private final Clock clock;

    public SystemCicsClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public LocalDateTime askTime() {
        return LocalDateTime.now(clock);
    }
}
