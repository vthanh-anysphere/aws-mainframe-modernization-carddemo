package com.example.carddemo.poc.maintenance.adapter.batch;

import com.example.carddemo.platform.cobol.RecordFiles;
import com.example.carddemo.poc.maintenance.adapter.jdbc.JdbcTransactionTypeTable;
import com.example.carddemo.poc.maintenance.application.MaintainTransactionTypes;
import com.example.carddemo.poc.maintenance.application.MaintenanceRun;
import com.example.carddemo.poc.maintenance.domain.MaintenanceRequest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Job MNTTRDB2 step STEP1 (COBTUPDT under DSN RUN), with its DD names as arguments:
 * {@code --job=transaction-type-maintenance --input=INPFILE --systsprt=SYSTSPRT.txt --jdbc-url=jdbc:postgresql:///db}.
 * The step return code is the process exit code. The JDBC URL names the database only; credentials come from the
 * platform (workload identity locally mapped to peer authentication), never from arguments.
 */
public final class TransactionTypeMaintenanceJob implements ApplicationRunner, ExitCodeGenerator {

    static final String NAME = "transaction-type-maintenance";

    private final AtomicInteger exitCode = new AtomicInteger();

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption("job") || !args.getOptionValues("job").contains(NAME)) {
            return;
        }
        Path systsprt = Path.of(single(args, "systsprt"));
        DataSource db = new DriverManagerDataSource(single(args, "jdbc-url"));
        exitCode.set(run(Path.of(single(args, "input")), systsprt, db).returnCode().value());
    }

    public MaintenanceRun run(Path input, Path systsprt, DataSource db) {
        if (!Files.isReadable(input)) {
            RecordFiles.writeLines(systsprt, List.of("OPEN FILE NOT OK"), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.KEEP);
            throw new IllegalStateException("INPFILE " + input + " cannot be opened; the legacy job does not stop here (BR-COBTUPDT-010, open question)");
        }
        List<MaintenanceRequest> requests = RecordFiles.readFixed(input, MaintenanceFileFormat.INPUT_REC).stream()
                .map(MaintenanceFileFormat::toRequest).toList();
        try (JdbcTransactionTypeTable table = JdbcTransactionTypeTable.open(db)) {
            MaintenanceRun result = new MaintainTransactionTypes(table).run(requests);
            RecordFiles.writeLines(systsprt, result.log(), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.KEEP);
            table.commit();
            return result;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode.get();
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.size() != 1) {
            throw new IllegalArgumentException("--" + name + "=<value> is required once for job " + NAME);
        }
        return values.get(0);
    }
}
