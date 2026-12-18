package com.example.carddemo.poc.accountinquiry.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import java.nio.charset.StandardCharsets;

/** REQUEST-MSG-COPY (app/app-vsam-mq/cbl/COACCT01.cbl:109-112), filled by MOVE REQUEST-MESSAGE (COACCT01.cbl:373). */
@BusinessRule("BR-COACCT01-004")
public record AccountInquiryRequest(String message) {

    public static final String INQUIRY_FUNCTION = "INQA";

    static final RecordLayout REQUEST_MSG_COPY = RecordLayout.builder("REQUEST-MSG-COPY", RequestBuffer.LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("WS-FUNC", 0, 4)
            .display("WS-KEY", 4, "9(11)")
            .alphanumeric("WS-FILLER", 15, 985)
            .build();

    public AccountInquiryRequest {
        if (message == null || message.length() != RequestBuffer.LENGTH) {
            throw new IllegalArgumentException("REQUEST-MSG-COPY is 1000 characters");
        }
    }

    public static AccountInquiryRequest from(RequestBuffer buffer) {
        return new AccountInquiryRequest(buffer.content());
    }

    /** WS-FUNC PIC X(04), positions 1-4. */
    public String function() {
        return record().text("WS-FUNC");
    }

    /** WS-KEY PIC 9(11), positions 5-15, as the characters received. */
    public String accountKeyText() {
        return record().text("WS-KEY");
    }

    /** WS-KEY as a number; throws {@code InvalidNumericDataException} when it holds anything but digits (open question). */
    public long accountId() {
        return record().number("WS-KEY").longValueExact();
    }

    /**
     * {@code IF WS-FUNC = 'INQA' AND WS-KEY > ZEROES} (COACCT01.cbl:393). The key is only evaluated for the INQA
     * function; a non-numeric key there has no defined result in the legacy code and stops the call.
     */
    @BusinessRule("BR-COACCT01-005")
    public boolean isAccountInquiry() {
        return function().equals(INQUIRY_FUNCTION) && accountId() > 0;
    }

    private FixedRecord record() {
        return REQUEST_MSG_COPY.read(message.getBytes(StandardCharsets.US_ASCII));
    }
}
