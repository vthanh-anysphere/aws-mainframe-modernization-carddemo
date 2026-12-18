package com.carddemo.modernization.dateinquiry.application;

import java.time.LocalDateTime;

/**
 * Port for EXEC CICS ASKTIME + FORMATTIME (CODATE01.cbl:343-353): the region's current local date and time, read
 * once per request. The use case never reads a clock itself.
 */
public interface DateInquiryClock {

    LocalDateTime askTime();
}
