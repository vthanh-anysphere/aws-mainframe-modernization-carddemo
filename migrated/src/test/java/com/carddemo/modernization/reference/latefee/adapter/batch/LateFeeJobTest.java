package com.carddemo.modernization.reference.latefee.adapter.batch;

import static org.assertj.core.api.Assertions.assertThat;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.reference.latefee.application.AssessLateFees;
import com.carddemo.modernization.reference.latefee.domain.LateFeeCalculator;
import com.carddemo.modernization.reference.latefee.domain.LateFeePolicy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A miniature parity case: fixed input bytes in, expected output bytes out, compared exactly. Real cases come
 * from the legacy run (phase 5 golden files); this one shows the shape.
 */
class LateFeeJobTest {

    private static final String INPUT =
            "INV0000001CUST0001" + "20251201" + "00012345{" + "O" + " ".repeat(24)
          + "INV0000002CUST0002" + "20260125" + "00050000{" + "O" + " ".repeat(24)
          + "INV0000003CUST0003" + "20251101" + "00000100}" + "O" + " ".repeat(24)
          + "INV0000004CUST0004" + "20251001" + "00200000{" + "P" + " ".repeat(24);

    @Test
    @DisplayName("REF-LATEFEE-001 REF-LATEFEE-002 REF-LATEFEE-003 job output is byte-for-byte as expected")
    void writesFeesAndControlReport(@TempDir Path dir) throws Exception {
        Path in = dir.resolve("INVOICES.DAT");
        Files.writeString(in, INPUT, StandardCharsets.US_ASCII);
        LateFeePolicy policy = new LateFeePolicy(new BigDecimal("0.015"),
                Money.of("5.00", LateFeeCalculator.FEE), Money.of("250.00", LateFeeCalculator.FEE), 10);
        LateFeeJob job = new LateFeeJob(new AssessLateFees(new LateFeeCalculator(policy)));

        job.run(in, dir.resolve("FEES.OUT"), dir.resolve("REPORT.OUT"), LocalDate.of(2026, 1, 31));

        assertThat(Files.readString(dir.resolve("FEES.OUT"), StandardCharsets.US_ASCII))
                .isEqualTo("INV0000001CUST0001" + "000185B" + " ".repeat(5));
        assertThat(Files.readString(dir.resolve("REPORT.OUT"), StandardCharsets.US_ASCII)).isEqualTo(
                "LATE FEE CONTROL REPORT          RUN DATE 20260131\n"
              + "RECORDS READ" + " ".repeat(20) + "4\n"
              + "INVOICES ASSESSED" + " ".repeat(15) + "1\n"
              + "TOTAL FEES" + " ".repeat(16) + "$18.52\n");
    }
}
