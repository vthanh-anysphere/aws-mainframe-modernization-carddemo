package com.carddemo.modernization.transactiontypeupdate.adapter.cics;

import com.carddemo.modernization.transactiontypeupdate.application.TypeUpdateClock;
import java.time.Clock;
import java.time.LocalDateTime;

/** FUNCTION CURRENT-DATE from a {@link Clock} (the region's local time zone in production). */
public final class TypeUpdateSystemClock implements TypeUpdateClock {

    private final Clock clock;

    public TypeUpdateSystemClock(Clock clock) {
        this.clock = clock;
    }

    @Override
    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
