package com.carddemo.modernization.reference.latefee.adapter.batch;

import com.carddemo.modernization.platform.cobol.CobolDates;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.RecordLayout;
import com.carddemo.modernization.platform.cobol.ZonedDecimal;
import com.carddemo.modernization.reference.latefee.domain.FeeAssessment;
import com.carddemo.modernization.reference.latefee.domain.Invoice;
import com.carddemo.modernization.reference.latefee.domain.LateFeeCalculator;
import java.nio.charset.StandardCharsets;

/**
 * The copybook layouts of the job's files and their mapping to domain types. This is the only class that knows
 * byte offsets; a change in the layout changes nothing else.
 */
final class InvoiceFileFormat {

    /** Input: 60-byte fixed records, ASCII with overpunched signs (an EBCDIC file transferred as text). */
    static final RecordLayout INVOICE = RecordLayout.builder("INVOICE-REC", 60, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("INV-ID", 0, 10)
            .alphanumeric("INV-CUST", 10, 8)
            .display("INV-DUE", 18, "9(8)")
            .display("INV-BAL", 26, "S9(7)V99")
            .alphanumeric("INV-STATUS", 35, 1)
            .build();

    /** Output: 30-byte fixed records, one per assessed invoice. */
    static final RecordLayout FEE = RecordLayout.builder("FEE-REC", 30, StandardCharsets.US_ASCII, ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("FEE-INV-ID", 0, 10)
            .alphanumeric("FEE-CUST", 10, 8)
            .display("FEE-AMT", 18, "S9(5)V99")
            .build();

    private InvoiceFileFormat() {
    }

    static Invoice toInvoice(FixedRecord r) {
        return new Invoice(r.text("INV-ID"), r.text("INV-CUST"),
                CobolDates.fromCcyymmdd(r.number("INV-DUE").intValueExact()),
                r.money("INV-BAL"), r.text("INV-STATUS"));
    }

    static FixedRecord toFeeRecord(FeeAssessment a) {
        return FEE.blank()
                .withText("FEE-INV-ID", a.invoice().invoiceId())
                .withText("FEE-CUST", a.invoice().customerId())
                .withMoney("FEE-AMT", a.fee().moveTo(LateFeeCalculator.FEE));
    }
}
