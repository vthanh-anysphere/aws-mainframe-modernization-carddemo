package com.example.carddemo.poc.typeupdate.adapter;

import com.example.carddemo.poc.typeupdate.application.TaskClock;
import java.time.LocalDateTime;

/** FUNCTION CURRENT-DATE: local date and time of the region. */
public final class SystemTaskClock implements TaskClock {

    @Override
    public LocalDateTime currentDateTime() {
        return LocalDateTime.now();
    }
}
