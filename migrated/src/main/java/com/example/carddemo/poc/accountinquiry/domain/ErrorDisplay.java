package com.example.carddemo.poc.accountinquiry.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.PicNumber;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * MQ-ERR-DISPLAY (app/app-vsam-mq/cbl/COACCT01.cbl:58-67), 113 bytes. Like the legacy group it lives for the whole
 * task: every MQ call copies its completion and reason codes in, error paths add a message and a queue name, and the
 * record that goes to the error queue or the display is whatever the group holds at that moment.
 */
public final class ErrorDisplay {

    public static final int LENGTH = 113;

    /** MOVE 'CICS RETREIVE' TO MQ-ERROR-PARA (COACCT01.cbl:200), spelt as in the source. */
    public static final String TRIGGER_SOURCE = "CICS RETREIVE";
    public static final String ERROR_QUEUE_OPEN_FAILED = "ERR MQOPEN ERR";
    public static final String INPUT_QUEUE_OPEN_FAILED = "INP MQOPEN ERR";
    public static final String REPLY_QUEUE_OPEN_FAILED = "OUT MQOPEN ERR";
    public static final String GET_FAILED = "INP MQGET ERR:";
    public static final String PUT_FAILED = "MQPUT ERR";
    public static final String CLOSE_FAILED = "MQCLOSE ERR";
    /** Moved into the 25-byte MQ-APPL-RETURN-MESSAGE, so only 'ERROR WHILE READING ACCTF' arrives (COACCT01.cbl:442-443). */
    public static final String ACCOUNT_READ_FAILED = "ERROR WHILE READING ACCTFILE";

    static final PicNumber CONDITION_CODE = PicNumber.of("9(02)");
    static final PicNumber REASON_CODE = PicNumber.of("9(05)");
    static final PicNumber CICS_RESP_DISPLAY = PicNumber.of("9(08)");

    static final RecordLayout MQ_ERR_DISPLAY = RecordLayout.builder("MQ-ERR-DISPLAY", LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("MQ-ERROR-PARA", 0, 25)
            .alphanumeric("MQ-APPL-RETURN-MESSAGE", 27, 25)
            .display("MQ-APPL-CONDITION-CODE", 54, "9(02)")
            .display("MQ-APPL-REASON-CODE", 58, "9(05)")
            .alphanumeric("MQ-APPL-QUEUE-NAME", 65, 48)
            .build();

    /** WS-CICS-RESP1-CD-D and WS-CICS-RESP2-CD-D (COACCT01.cbl:29-30), both VALUE ZERO. */
    static final RecordLayout CICS_RESP_CODES = RecordLayout.builder("WS-CICS-RESP-CDS-D", 16, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("WS-CICS-RESP1-CD-D", 0, "9(08)")
            .display("WS-CICS-RESP2-CD-D", 8, "9(08)")
            .build();

    static final RecordLayout ERROR_MESSAGE = RecordLayout.builder("ERROR-MESSAGE", RequestBuffer.LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("ERROR-MESSAGE", 0, RequestBuffer.LENGTH)
            .build();

    private final FixedRecord group;

    private ErrorDisplay(FixedRecord group) {
        this.group = group;
    }

    /** INITIALIZE MQ-ERR-DISPLAY (COACCT01.cbl:185): spaces and zeros; the FILLERs keep VALUE SPACES. */
    public static ErrorDisplay initial() {
        return new ErrorDisplay(MQ_ERR_DISPLAY.blank());
    }

    /** MOVE MQ-CONDITION-CODE / MQ-REASON-CODE (or the file RESP / RESP2) into the unsigned 2- and 5-digit fields. */
    @BusinessRule({"BR-COACCT01-010", "BR-COACCT01-012"})
    public ErrorDisplay withCodes(int conditionCode, int reasonCode) {
        return new ErrorDisplay(group
                .withMoney("MQ-APPL-CONDITION-CODE", CONDITION_CODE.store(BigDecimal.valueOf(conditionCode), CobolRounding.TRUNCATION))
                .withMoney("MQ-APPL-REASON-CODE", REASON_CODE.store(BigDecimal.valueOf(reasonCode), CobolRounding.TRUNCATION)));
    }

    /** MOVE queue name TO MQ-APPL-QUEUE-NAME and MOVE text TO MQ-APPL-RETURN-MESSAGE (cut to 25 characters). */
    @BusinessRule({"BR-COACCT01-003", "BR-COACCT01-010", "BR-COACCT01-013", "BR-COACCT01-015"})
    public ErrorDisplay withFailure(String returnMessage, String queueName) {
        return new ErrorDisplay(group.withText("MQ-APPL-RETURN-MESSAGE", returnMessage).withText("MQ-APPL-QUEUE-NAME", queueName));
    }

    /**
     * The trigger could not be retrieved (COACCT01.cbl:200-206): 'RESP: ', RESP as 8 digits, then WS-CICS-RESP2-CD-D,
     * which line 202 never fills (it moves RESP2 to itself), so it is always 00000000, then 'END'.
     */
    @BusinessRule("BR-COACCT01-002")
    public ErrorDisplay withTriggerFailure(int resp, int resp2) {
        FixedRecord codes = CICS_RESP_CODES.blank()
                .withMoney("WS-CICS-RESP1-CD-D", CICS_RESP_DISPLAY.store(BigDecimal.valueOf(resp), CobolRounding.TRUNCATION));
        String text = "RESP: " + codes.text("WS-CICS-RESP1-CD-D") + codes.text("WS-CICS-RESP2-CD-D") + "END";
        return new ErrorDisplay(group.withText("MQ-ERROR-PARA", TRIGGER_SOURCE).withText("MQ-APPL-RETURN-MESSAGE", text));
    }

    /** The 113 characters DISPLAYed when the error queue itself fails. */
    public String text() {
        return new String(group.toBytes(), StandardCharsets.US_ASCII);
    }

    /** MOVE MQ-ERR-DISPLAY TO ERROR-MESSAGE: the 1000-character error record, spaces after position 113. */
    @BusinessRule("BR-COACCT01-012")
    public String errorRecord() {
        return new String(ERROR_MESSAGE.blank().withText("ERROR-MESSAGE", text()).toBytes(), StandardCharsets.US_ASCII);
    }
}
