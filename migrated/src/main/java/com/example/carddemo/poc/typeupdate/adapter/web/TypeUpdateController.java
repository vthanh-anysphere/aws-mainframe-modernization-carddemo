package com.example.carddemo.poc.typeupdate.adapter.web;

import com.example.carddemo.poc.typeupdate.adapter.TaskTable;
import com.example.carddemo.poc.typeupdate.adapter.TaskTables;
import com.example.carddemo.poc.typeupdate.adapter.TypeUpdateConfiguration;
import com.example.carddemo.poc.typeupdate.application.LegacyProgramFacade;
import com.example.carddemo.poc.typeupdate.application.MaintainTransactionType;
import com.example.carddemo.poc.typeupdate.application.TaskClock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Transaction CTTU over HTTP: each POST is one pseudo-conversational task with its own unit of work. */
@ConditionalOnProperty(TypeUpdateConfiguration.JDBC_URL)
@RestController
public class TypeUpdateController {

    private final TaskTables tables;
    private final LegacyProgramFacade legacy;
    private final TaskClock clock;

    public TypeUpdateController(TaskTables tables, LegacyProgramFacade legacy, TaskClock clock) {
        this.tables = tables;
        this.legacy = legacy;
        this.clock = clock;
    }

    @PostMapping("/transactions/cttu")
    public TypeUpdateResponse task(@RequestBody TypeUpdateRequest request) {
        try (TaskTable table = tables.openForTask()) {
            MaintainTransactionType program = new MaintainTransactionType(table, legacy, clock, CommareaCodec.cardDemoLayout());
            return TypeUpdateResponse.of(program.handle(request.toScreenRequest()));
        }
    }
}
