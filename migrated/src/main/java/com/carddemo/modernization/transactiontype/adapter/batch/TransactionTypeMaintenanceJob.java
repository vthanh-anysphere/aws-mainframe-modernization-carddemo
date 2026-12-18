package com.carddemo.modernization.transactiontype.adapter.batch;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.RecordFiles;
import com.carddemo.modernization.platform.cobol.RecordLayout;
import com.carddemo.modernization.platform.cobol.ZonedDecimal;
import com.carddemo.modernization.transactiontype.adapter.jdbc.JdbcTransactionTypeStore;
import com.carddemo.modernization.transactiontype.adapter.jdbc.TransactionTypeDbProperties;
import com.carddemo.modernization.transactiontype.application.MaintainTransactionTypes;
import com.carddemo.modernization.transactiontype.application.MaintenanceRun;
import com.carddemo.modernization.transactiontype.domain.MaintenanceMessages;
import com.carddemo.modernization.transactiontype.domain.MaintenanceRecord;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;

/**
 * Job MNTTRDB2 step STEP1 (RUN PROGRAM(COBTUPDT)), with its DD names as arguments:
 * {@code --job=cobtupdt --inpfile=INPFILE.dat --systsprt=SYSTSPRT.txt}. The process exit code is the step return
 * code.
 */
public final class TransactionTypeMaintenanceJob implements ApplicationRunner, ExitCodeGenerator {

    static final String NAME = "cobtupdt";

    /** FD TR-RECORD, RECORDING MODE F, 53 bytes (COBTUPDT.cbl:39-46). */
    static final RecordLayout INPFILE = RecordLayout.builder("INPFILE", MaintenanceRecord.LENGTH, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("INPUT-REC-TYPE", 0, 1)
            .alphanumeric("INPUT-REC-NUMBER", 1, 2)
            .alphanumeric("INPUT-REC-DESC", 3, 50)
            .build();

    private final MaintainTransactionTypes useCase;
    private final TransactionTypeDbProperties db;
    private final AtomicInteger returnCode = new AtomicInteger();

    public TransactionTypeMaintenanceJob(MaintainTransactionTypes useCase, TransactionTypeDbProperties db) {
        this.useCase = useCase;
        this.db = db;
    }

    /**
     * The job step (BR-COBTUPDT-017) opens INPFILE and reads it to the end. An unreadable file writes the legacy
     * message and stops (BR-COBTUPDT-014, deviation OQ-6-2); a file that is not whole 53-byte records stops the job
     * instead of re-applying the previous record (BR-COBTUPDT-016, deviation OQ-6-4).
     */
    @Override
    @BusinessRule({"BR-COBTUPDT-014", "BR-COBTUPDT-016", "BR-COBTUPDT-017"})
    public void run(ApplicationArguments args) {
        List<String> jobs = args.getOptionValues("job");
        if (jobs == null || !jobs.contains(NAME)) {
            return;
        }
        Path inpfile = Path.of(single(args, "inpfile"));
        Path systsprt = Path.of(single(args, "systsprt"));
        if (!Files.isReadable(inpfile)) {
            RecordFiles.writeLines(systsprt, List.of(MaintenanceMessages.OPEN_NOT_OK), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.KEEP);
            throw new IllegalStateException(inpfile + " cannot be opened; the legacy program would loop here (MIGRATION_NOTES OQ-6-2)");
        }
        List<MaintenanceRecord> records = RecordFiles.readFixed(inpfile, INPFILE).stream().map(TransactionTypeMaintenanceJob::toRecord).toList();
        MaintenanceRun result;
        try (JdbcTransactionTypeStore store = JdbcTransactionTypeStore.open(db)) {
            result = useCase.run(records, store);
            store.commit();
        }
        RecordFiles.writeLines(systsprt, result.systsprt(), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.KEEP);
        returnCode.set(result.returnCode());
    }

    @Override
    public int getExitCode() {
        return returnCode.get();
    }

    static MaintenanceRecord toRecord(FixedRecord r) {
        return new MaintenanceRecord(r.text("INPUT-REC-TYPE"), r.text("INPUT-REC-NUMBER"), r.text("INPUT-REC-DESC"));
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.size() != 1) {
            throw new IllegalArgumentException("--" + name + "=<value> is required once for job " + NAME);
        }
        return values.get(0);
    }
}
