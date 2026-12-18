package com.example.carddemo.poc.maintenance.adapter.batch;

import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import com.example.carddemo.poc.maintenance.domain.MaintenanceRequest;
import java.nio.charset.StandardCharsets;

/** INPFILE of job MNTTRDB2: RECORDING MODE F, 53-byte records, ASCII. The only class that knows the offsets. */
final class MaintenanceFileFormat {

    static final RecordLayout INPUT_REC = RecordLayout.builder("WS-INPUT-REC", MaintenanceRequest.LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("INPUT-REC-TYPE", 0, 1)
            .alphanumeric("INPUT-REC-NUMBER", 1, 2)
            .alphanumeric("INPUT-REC-DESC", 3, 50)
            .build();

    private MaintenanceFileFormat() {
    }

    static MaintenanceRequest toRequest(FixedRecord r) {
        return new MaintenanceRequest(r.text("INPUT-REC-TYPE"), r.text("INPUT-REC-NUMBER"), r.text("INPUT-REC-DESC"));
    }
}
