package com.carddemo.modernization.reference.latefee.adapter.batch;

import com.carddemo.modernization.platform.cobol.CobolDates;
import com.carddemo.modernization.platform.cobol.EditedPicture;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.RecordFiles;
import com.carddemo.modernization.reference.latefee.application.AssessLateFees;
import com.carddemo.modernization.reference.latefee.application.AssessmentRun;
import com.carddemo.modernization.reference.latefee.domain.ControlTotals;
import com.carddemo.modernization.reference.latefee.domain.Invoice;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/**
 * The batch entry point, with the job's DD names and control card as arguments:
 * {@code --job=late-fees --input=INVOICES.DAT --fees=FEES.OUT --report=REPORT.OUT --run-date=20260131}.
 * Outputs go to files only; stdout belongs to logging.
 */
public final class LateFeeJob implements ApplicationRunner {

    static final String NAME = "late-fees";
    private static final EditedPicture COUNT = EditedPicture.of("ZZZ,ZZ9");
    private static final EditedPicture AMOUNT = EditedPicture.of("$$$,$$$,$$9.99-");

    private final AssessLateFees useCase;

    public LateFeeJob(AssessLateFees useCase) {
        this.useCase = useCase;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!args.containsOption("job") || !args.getOptionValues("job").contains(NAME)) {
            return;
        }
        run(Path.of(single(args, "input")), Path.of(single(args, "fees")), Path.of(single(args, "report")),
                CobolDates.fromCcyymmdd(Integer.parseInt(single(args, "run-date"))));
    }

    public AssessmentRun run(Path input, Path fees, Path report, LocalDate runDate) {
        List<Invoice> invoices = RecordFiles.readFixed(input, InvoiceFileFormat.INVOICE).stream().map(InvoiceFileFormat::toInvoice).toList();
        AssessmentRun result = useCase.run(invoices, runDate);
        List<FixedRecord> out = result.assessments().stream().map(InvoiceFileFormat::toFeeRecord).toList();
        RecordFiles.writeFixed(fees, out);
        RecordFiles.writeLines(report, reportLines(result.totals(), runDate), StandardCharsets.US_ASCII, RecordFiles.TrailingSpaces.TRIM);
        return result;
    }

    static List<String> reportLines(ControlTotals totals, LocalDate runDate) {
        return List.of(
                "LATE FEE CONTROL REPORT          RUN DATE " + CobolDates.toCcyymmdd(runDate),
                "RECORDS READ              " + COUNT.format(BigDecimal.valueOf(totals.recordsRead())),
                "INVOICES ASSESSED         " + COUNT.format(BigDecimal.valueOf(totals.invoicesAssessed())),
                "TOTAL FEES        " + AMOUNT.format(totals.totalFees()));
    }

    private static String single(ApplicationArguments args, String name) {
        List<String> values = args.getOptionValues(name);
        if (values == null || values.size() != 1) {
            throw new IllegalArgumentException("--" + name + "=<value> is required once for job " + NAME);
        }
        return values.get(0);
    }
}
