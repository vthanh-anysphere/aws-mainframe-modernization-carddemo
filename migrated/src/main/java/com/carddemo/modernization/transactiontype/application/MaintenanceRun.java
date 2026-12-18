package com.carddemo.modernization.transactiontype.application;

import java.util.List;

/** What one COBTUPDT step leaves behind: the SYSTSPRT lines in order and the step return code. */
public record MaintenanceRun(List<String> systsprt, int returnCode) {

    public MaintenanceRun {
        systsprt = List.copyOf(systsprt);
    }
}
