package com.example.modernization.poc.cobtupdt;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.modernization.shared.cobol.Pic;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.support.TransactionOperations;

class MntTrDb2JobRunnerTest {

    @TempDir
    Path dir;

    @Test
    @DisplayName("BR-COBTUPDT-014 BR-COBTUPDT-008 job writes SYSTSPRT with trailing spaces kept and RETURN-CODE")
    void writesSystsprtAndReturnCode() throws Exception {
        Path in = dir.resolve("INPFILE");
        Files.writeString(in, Pic.x("A01Purchase", 53) + Pic.x("U02Missing", 53), StandardCharsets.ISO_8859_1);
        Path out = dir.resolve("out");
        InMemoryTransactionTypeMaintenance table = new InMemoryTransactionTypeMaintenance();
        MntTrDb2JobRunner runner = new MntTrDb2JobRunner(new Cobtupdt(table),
                TransactionOperations.withoutTransaction());

        runner.run(new DefaultApplicationArguments("--input=" + dir, "--output=" + out));

        assertThat(Files.readString(out.resolve("SYSTSPRT.txt"), StandardCharsets.ISO_8859_1)).isEqualTo(
                "OPEN FILE OK\n"
                        + "PROCESSING   " + Pic.x("A01Purchase", 53) + "\n"
                        + "ADDING RECORD\n"
                        + "RECORD INSERTED SUCCESSFULLY\n"
                        + "PROCESSING   " + Pic.x("U02Missing", 53) + "\n"
                        + "UPDATING RECORD\n"
                        + Pic.x("No records found.", 80) + "\n");
        assertThat(Files.readString(out.resolve("RETURN-CODE.txt"))).isEqualTo("4\n");
    }

    @Test
    @DisplayName("BR-COBTUPDT-012 an INPFILE that cannot be opened logs OPEN FILE NOT OK and applies nothing")
    void openFailure() throws Exception {
        Path out = dir.resolve("out");
        InMemoryTransactionTypeMaintenance table = new InMemoryTransactionTypeMaintenance();
        MntTrDb2JobRunner runner = new MntTrDb2JobRunner(new Cobtupdt(table),
                TransactionOperations.withoutTransaction());

        runner.run(new DefaultApplicationArguments("--input=" + dir.resolve("missing"), "--output=" + out));

        assertThat(Files.readString(out.resolve("SYSTSPRT.txt"))).isEqualTo("OPEN FILE NOT OK\n");
        assertThat(Files.readString(out.resolve("RETURN-CODE.txt"))).isEqualTo("ABEND\n");
        assertThat(table.rows).isEmpty();
    }

    @Test
    @DisplayName("runner bean exists only when carddemo.job=MNTTRDB2")
    void conditionalOnJobProperty() {
        ApplicationContextRunner ctx = new ApplicationContextRunner()
                .withBean(Cobtupdt.class, () -> new Cobtupdt(new InMemoryTransactionTypeMaintenance()))
                .withBean(TransactionOperations.class, TransactionOperations::withoutTransaction)
                .withUserConfiguration(MntTrDb2JobRunner.class);

        ctx.run(c -> assertThat(c).doesNotHaveBean(MntTrDb2JobRunner.class));
        ctx.withPropertyValues("carddemo.job=OTHER")
                .run(c -> assertThat(c).doesNotHaveBean(MntTrDb2JobRunner.class));
        ctx.withPropertyValues("carddemo.job=MNTTRDB2")
                .run(c -> assertThat(c).hasSingleBean(MntTrDb2JobRunner.class));
    }
}
