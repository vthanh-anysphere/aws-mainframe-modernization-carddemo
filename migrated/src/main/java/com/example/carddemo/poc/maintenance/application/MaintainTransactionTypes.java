package com.example.carddemo.poc.maintenance.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.maintenance.domain.Action;
import com.example.carddemo.poc.maintenance.domain.MaintenanceRequest;
import com.example.carddemo.poc.maintenance.domain.MessageArea;
import com.example.carddemo.poc.maintenance.domain.ReturnCode;
import com.example.carddemo.poc.maintenance.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.ArrayList;
import java.util.List;

/**
 * The use case behind job MNTTRDB2 (COBTUPDT). It keeps the legacy order of operations: open, then for each record
 * in file order echo it, route it on the action code and apply one SQL statement; the message area and the return
 * code flow from record to record like the legacy working storage, but as values.
 */
public final class MaintainTransactionTypes {

    private final TransactionTypeTable table;

    public MaintainTransactionTypes(TransactionTypeTable table) {
        this.table = table;
    }

    @BusinessRule({"BR-COBTUPDT-001", "BR-COBTUPDT-010"})
    public MaintenanceRun run(List<MaintenanceRequest> requestsInFileOrder) {
        List<String> log = new ArrayList<>();
        log.add("OPEN FILE OK");
        State state = new State(MessageArea.initial(), ReturnCode.initial());
        for (MaintenanceRequest request : requestsInFileOrder) {
            log.add("PROCESSING   " + request.asRecord());
            state = treat(request, state, log);
        }
        return new MaintenanceRun(log, state.returnCode());
    }

    @BusinessRule({"BR-COBTUPDT-002", "BR-COBTUPDT-003"})
    private State treat(MaintenanceRequest request, State state, List<String> log) {
        Action action = request.action();
        return switch (action) {
            case ADD -> {
                log.add(action.logLine());
                yield insert(request, state, log);
            }
            case UPDATE -> {
                log.add(action.logLine());
                yield update(request, state, log);
            }
            case DELETE -> {
                log.add(action.logLine());
                yield delete(request, state, log);
            }
            case COMMENT -> {
                log.add(action.logLine());
                yield state;
            }
            case INVALID -> abend(state.message().invalidAction(), state.returnCode(), log);
        };
    }

    @BusinessRule({"BR-COBTUPDT-004", "BR-COBTUPDT-009"})
    private State insert(MaintenanceRequest request, State state, List<String> log) {
        SqlOutcome outcome = table.executeInsert(new TransactionType(request.typeCode(), request.description()));
        ReturnCode rc = state.returnCode().afterSqlStatement();
        if (outcome.isSuccess()) {
            log.add("RECORD INSERTED SUCCESSFULLY");
            return new State(state.message(), rc);
        }
        if (outcome.isError()) {
            return abend(state.message().databaseError(outcome.sqlcode()), rc, log);
        }
        return new State(state.message(), rc);
    }

    @BusinessRule({"BR-COBTUPDT-005", "BR-COBTUPDT-009"})
    private State update(MaintenanceRequest request, State state, List<String> log) {
        SqlOutcome outcome = table.executeUpdate(new TransactionType(request.typeCode(), request.description()));
        return afterChange(outcome, "RECORD UPDATED SUCCESSFULLY", state, log);
    }

    @BusinessRule({"BR-COBTUPDT-006", "BR-COBTUPDT-009"})
    private State delete(MaintenanceRequest request, State state, List<String> log) {
        SqlOutcome outcome = table.executeDelete(request.typeCode());
        return afterChange(outcome, "RECORD DELETED SUCCESSFULLY", state, log);
    }

    @BusinessRule({"BR-COBTUPDT-007", "BR-COBTUPDT-012"})
    private State afterChange(SqlOutcome outcome, String successLine, State state, List<String> log) {
        ReturnCode rc = state.returnCode().afterSqlStatement();
        if (outcome.isSuccess()) {
            log.add(successLine);
            return new State(state.message(), rc);
        }
        if (outcome.isNotFound()) {
            return abend(state.message().noRecordsFound(), rc, log);
        }
        if (outcome.isError()) {
            return abend(state.message().databaseError(outcome.sqlcode()), rc, log);
        }
        return new State(state.message(), rc);
    }

    /** 9999-ABEND: DISPLAY WS-RETURN-MSG (all 80 characters), MOVE 4 TO RETURN-CODE, and carry on. */
    @BusinessRule({"BR-COBTUPDT-003", "BR-COBTUPDT-008"})
    private static State abend(MessageArea message, ReturnCode rc, List<String> log) {
        log.add(message.text());
        return new State(message, rc.afterError());
    }

    private record State(MessageArea message, ReturnCode returnCode) {
    }
}
