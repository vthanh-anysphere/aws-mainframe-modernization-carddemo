package com.carddemo.modernization.dateinquiry.adapter.clock;

import com.carddemo.modernization.dateinquiry.application.DateInquiryClock;
import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * EXEC CICS ASKTIME + FORMATTIME (CODATE01.cbl:343-353): the current time in the zone the region runs in. The
 * zone is configuration (open question on BR-CODATE01-010: which clock is the business time).
 */
@BusinessRule("BR-CODATE01-010")
public final class DateInquirySystemClock implements DateInquiryClock {

    private final ZoneId zone;

    public DateInquirySystemClock(ZoneId zone) {
        this.zone = zone;
    }

    @Override
    public LocalDateTime askTime() {
        return ZonedDateTime.now(zone).toLocalDateTime();
    }
}
