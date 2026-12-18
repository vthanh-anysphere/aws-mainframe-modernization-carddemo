package com.carddemo.modernization.transactiontype.adapter.batch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carddemo.modernization.platform.cobol.RecordFiles;
import com.carddemo.modernization.transactiontype.adapter.jdbc.TransactionTypeDbProperties;
import com.carddemo.modernization.transactiontype.application.MaintainTransactionTypes;
import com.carddemo.modernization.transactiontype.domain.MaintenanceRecord;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;

class TransactionTypeMaintenanceJobTest {

    @TempDir
    Path dir;

    private final TransactionTypeMaintenanceJob job = new TransactionTypeMaintenanceJob(new MaintainTransactionTypes(),
            new TransactionTypeDbProperties("jdbc:postgresql://127.0.0.1:1/unused", "unused", "unused"));

    private DefaultApplicationArguments args(Path inpfile) {
        return new DefaultApplicationArguments("--job=cobtupdt", "--inpfile=" + inpfile, "--systsprt=" + dir.resolve("SYSTSPRT.txt"));
    }

    @Test
    @DisplayName("BR-COBTUPDT-001: INPFILE is 53-byte records: action 1, type code 2, description 50")
    void input_record_layout() throws IOException {
        Path in = dir.resolve("INPFILE.dat");
        Files.writeString(in, "A08" + String.format("%-50s", "BALANCE TRANSFER"), StandardCharsets.US_ASCII);

        MaintenanceRecord r = TransactionTypeMaintenanceJob.toRecord(RecordFiles.readFixed(in, TransactionTypeMaintenanceJob.INPFILE).get(0));

        assertThat(r.image()).hasSize(MaintenanceRecord.LENGTH).startsWith("A08BALANCE TRANSFER");
        assertThat(r.typeCode()).isEqualTo("08");
    }

    @Test
    @DisplayName("BR-COBTUPDT-014: an INPFILE that cannot be opened prints OPEN FILE NOT OK (then stops: OQ-6-2)")
    void open_failure() throws IOException {
        assertThatThrownBy(() -> job.run(args(dir.resolve("missing.dat")))).isInstanceOf(IllegalStateException.class);

        assertThat(Files.readAllLines(dir.resolve("SYSTSPRT.txt"))).containsExactly("OPEN FILE NOT OK");
    }

    @Test
    @DisplayName("BR-COBTUPDT-016: a read that does not return a whole record stops the job (OQ-6-4) before any SQL")
    void read_error() throws IOException {
        Path in = dir.resolve("INPFILE.dat");
        Files.writeString(in, "A08SHORT", StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> job.run(args(in))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("53-byte");
        assertThat(dir.resolve("SYSTSPRT.txt")).doesNotExist();
    }

    @Test
    @DisplayName("BR-COBTUPDT-017: only the MNTTRDB2 step (--job=cobtupdt) runs; the exit code is the step return code")
    void job_step() {
        job.run(new DefaultApplicationArguments("--job=db-migrate"));

        assertThat(job.getExitCode()).isZero();
        assertThat(dir.resolve("SYSTSPRT.txt")).doesNotExist();
    }
}
