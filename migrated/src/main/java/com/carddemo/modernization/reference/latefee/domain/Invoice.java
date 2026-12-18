package com.carddemo.modernization.reference.latefee.domain;

import com.carddemo.modernization.platform.cobol.Money;
import com.carddemo.modernization.platform.cobol.PicNumber;
import java.time.LocalDate;

/** One invoice record, typed. The copybook's byte layout lives in the adapter, not here. */
public record Invoice(String invoiceId, String customerId, LocalDate dueDate, Money openBalance, String statusCode) {

    /** {@code PIC S9(7)V99}. */
    public static final PicNumber BALANCE = PicNumber.of("S9(7)V99");

    public InvoiceStatus status() {
        return InvoiceStatus.ofCode(statusCode);
    }
}
