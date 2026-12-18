package com.example.carddemo.poc.maintenance.application;

import com.example.carddemo.poc.maintenance.domain.ReturnCode;
import java.util.List;

/** The job log (SYSTSPRT lines, in DISPLAY order) and the step return code. */
public record MaintenanceRun(List<String> log, ReturnCode returnCode) {

    public MaintenanceRun {
        log = List.copyOf(log);
    }
}
