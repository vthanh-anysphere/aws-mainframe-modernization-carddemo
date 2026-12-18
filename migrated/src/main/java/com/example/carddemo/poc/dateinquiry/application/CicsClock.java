package com.example.carddemo.poc.dateinquiry.application;

import java.time.LocalDateTime;

/**
 * EXEC CICS ASKTIME ABSTIME(WS-ABS-TIME) and the local date and time FORMATTIME derives from it
 * (CODATE01.cbl:343-353). The adapter reads the clock; the domain only formats what it is given.
 */
public interface CicsClock {

    LocalDateTime askTime();
}
