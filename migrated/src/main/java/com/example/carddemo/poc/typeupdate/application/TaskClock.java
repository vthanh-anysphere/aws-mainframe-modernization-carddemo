package com.example.carddemo.poc.typeupdate.application;

import java.time.LocalDateTime;

/** FUNCTION CURRENT-DATE for the screen header; supplied by the adapter so the core never reads the system clock. */
public interface TaskClock {

    LocalDateTime currentDateTime();
}
