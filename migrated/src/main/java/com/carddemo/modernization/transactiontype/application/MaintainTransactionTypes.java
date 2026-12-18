package com.carddemo.modernization.transactiontype.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontype.domain.MaintenanceAction;
import com.carddemo.modernization.transactiontype.domain.MaintenanceMessages;
import com.carddemo.modernization.transactiontype.domain.MaintenanceRecord;
import com.carddemo.modernization.transactiontype.domain.MessageArea;
import com.carddemo.modernization.transactiontype.domain.SqlOutcome;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * COBTUPDT: apply add, update and delete records to the transaction type table in file order, echoing each record
 * and reporting each result on SYSTSPRT. The message area and return code flow through the loop as values.
 */
public final class MaintainTransactionTypes {

    static final int RECORD_REJECTED = 4;

    /** The input opened (WS-INF-STATUS = '00'); the records are processed to end of file. */
    @BusinessRule({"BR-COBTUPDT-015", "BR-COBTUPDT-018"})
    public MaintenanceRun run(List<MaintenanceRecord> recordsInFileOrder, TransactionTypeStore store) {
        List<String> log = new ArrayList<>();
        log.add(MaintenanceMessages.OPEN_OK);
        Step step = new Step(MessageArea.initial(), 0);
        for (MaintenanceRecord rec : recordsInFileOrder) {
            log.add(MaintenanceMessages.PROCESSING + rec.image());
            step = treat(rec, store, step, log);
        }
        return new MaintenanceRun(log, step.returnCode());
    }

    private static Step treat(MaintenanceRecord rec, TransactionTypeStore store, Step step, List<String> log) {
        Optional<MaintenanceAction> action = MaintenanceAction.of(rec.action());
        if (action.isEmpty()) {
            return rejectAction(step, log);
        }
        return switch (action.get()) {
            case ADD -> add(rec, store, step, log);
            case UPDATE -> update(rec, store, step, log);
            case DELETE -> delete(rec, store, step, log);
            case COMMENT -> comment(step, log);
        };
    }

    @BusinessRule({"BR-COBTUPDT-004", "BR-COBTUPDT-012"})
    private static Step rejectAction(Step step, List<String> log) {
        return step.abend(step.message().string(MaintenanceMessages.TYPE_NOT_VALID), log);
    }

    @BusinessRule("BR-COBTUPDT-003")
    private static Step comment(Step step, List<String> log) {
        log.add(MaintenanceMessages.IGNORING);
        return step;
    }

    /** The whole 50-character description is bound, trailing spaces included (BR-COBTUPDT-006). */
    @BusinessRule({"BR-COBTUPDT-005", "BR-COBTUPDT-006", "BR-COBTUPDT-007"})
    private static Step add(MaintenanceRecord rec, TransactionTypeStore store, Step step, List<String> log) {
        log.add(MaintenanceMessages.ADDING);
        SqlOutcome outcome = store.saveNew(rec.typeCode(), rec.description());
        if (outcome.isSuccess()) {
            log.add(MaintenanceMessages.INSERTED);
            return step;
        }
        return outcome.isError() ? step.abend(step.message().string(MaintenanceMessages.tableError(outcome)), log) : step;
    }

    @BusinessRule({"BR-COBTUPDT-006", "BR-COBTUPDT-008"})
    private static Step update(MaintenanceRecord rec, TransactionTypeStore store, Step step, List<String> log) {
        log.add(MaintenanceMessages.UPDATING);
        SqlOutcome outcome = store.saveDescription(rec.typeCode(), rec.description());
        if (outcome.isSuccess()) {
            log.add(MaintenanceMessages.UPDATED);
            return step;
        }
        return notFoundOrError(outcome, step, log);
    }

    @BusinessRule("BR-COBTUPDT-009")
    private static Step delete(MaintenanceRecord rec, TransactionTypeStore store, Step step, List<String> log) {
        log.add(MaintenanceMessages.DELETING);
        SqlOutcome outcome = store.removeType(rec.typeCode());
        if (outcome.isSuccess()) {
            log.add(MaintenanceMessages.DELETED);
            return step;
        }
        return notFoundOrError(outcome, step, log);
    }

    @BusinessRule({"BR-COBTUPDT-010", "BR-COBTUPDT-011"})
    private static Step notFoundOrError(SqlOutcome outcome, Step step, List<String> log) {
        if (outcome.isNotFound()) {
            return step.abend(step.message().string(MaintenanceMessages.NO_RECORDS), log);
        }
        if (outcome.isError()) {
            return step.abend(step.message().string(MaintenanceMessages.tableError(outcome)), log);
        }
        return step;
    }

    /** The message area and RETURN-CODE carried from record to record. */
    private record Step(MessageArea message, int returnCode) {

        /** 9999-ABEND (COBTUPDT.cbl:230-233): display the whole area, set return code 4, carry on. */
        @BusinessRule("BR-COBTUPDT-012")
        Step abend(MessageArea area, List<String> log) {
            log.add(area.text());
            return new Step(area, RECORD_REJECTED);
        }
    }
}
