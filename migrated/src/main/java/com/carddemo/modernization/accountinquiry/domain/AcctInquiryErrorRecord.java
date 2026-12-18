package com.carddemo.modernization.accountinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.PicNumber;
import com.carddemo.modernization.platform.cobol.RecordLayout;
import com.carddemo.modernization.platform.cobol.ZonedDecimal;
import java.math.BigDecimal;

/**
 * MQ-ERR-DISPLAY (COACCT01.cbl:58-67), 113 bytes. It is INITIALIZEd once per run (COACCT01.cbl:185) and then only
 * the fields a step moves are changed, so a field the failing step does not set keeps the value of the last queue
 * operation. Every change returns a new record.
 */
public final class AcctInquiryErrorRecord {

    public static final int LENGTH = 113;

    /** Error texts, as moved into MQ-APPL-RETURN-MESSAGE PIC X(25) (cut on the right when longer). */
    public static final String ERROR_QUEUE_OPEN_FAILED = "ERR MQOPEN ERR";
    public static final String REQUEST_QUEUE_OPEN_FAILED = "INP MQOPEN ERR";
    public static final String REPLY_QUEUE_OPEN_FAILED = "OUT MQOPEN ERR";
    public static final String REQUEST_READ_FAILED = "INP MQGET ERR:";
    public static final String FILE_READ_FAILED = "ERROR WHILE READING ACCTFILE";
    public static final String PUT_FAILED = "MQPUT ERR";
    public static final String CLOSE_FAILED = "MQCLOSE ERR";
    /** MQ-ERROR-PARA of the trigger-read failure, misspelt as in COACCT01.cbl:200. */
    public static final String TRIGGER_STEP = "CICS RETREIVE";

    private static final PicNumber CONDITION_CODE = PicNumber.of("9(02)");
    private static final PicNumber REASON_CODE = PicNumber.of("9(05)");
    private static final PicNumber RESPONSE_DISPLAY = PicNumber.of("9(08)");

    private static final RecordLayout LAYOUT = RecordLayout.builder("MQ-ERR-DISPLAY", LENGTH,
                    AcctInquiryMessageArea.CHARSET, AcctInquiryMessageArea.ZONED)
            .alphanumeric("MQ-ERROR-PARA", 0, 25)
            .alphanumeric("MQ-APPL-RETURN-MESSAGE", 27, 25)
            .display("MQ-APPL-CONDITION-CODE", 54, "9(02)")
            .display("MQ-APPL-REASON-CODE", 58, "9(05)")
            .alphanumeric("MQ-APPL-QUEUE-NAME", 65, 48)
            .build();

    private final FixedRecord record;

    private AcctInquiryErrorRecord(FixedRecord record) {
        this.record = record;
    }

    /** INITIALIZE MQ-ERR-DISPLAY: spaces and zeros; the FILLERs keep their VALUE SPACES. */
    @BusinessRule("BR-COACCT01-019")
    public static AcctInquiryErrorRecord initial() {
        return new AcctInquiryErrorRecord(LAYOUT.blank());
    }

    /**
     * MOVE MQ-CONDITION-CODE / MQ-REASON-CODE (signed binary) TO the 9(02) and 9(05) display fields: the sign is
     * dropped and only the low-order digits are kept. The codes are the transport's own (OQ-6-3).
     */
    @BusinessRule("BR-COACCT01-019")
    public AcctInquiryErrorRecord withCodes(long conditionCode, long reasonCode) {
        return new AcctInquiryErrorRecord(record
                .withMoney("MQ-APPL-CONDITION-CODE", CONDITION_CODE.store(BigDecimal.valueOf(conditionCode), CobolRounding.TRUNCATION))
                .withMoney("MQ-APPL-REASON-CODE", REASON_CODE.store(BigDecimal.valueOf(reasonCode), CobolRounding.TRUNCATION)));
    }

    public AcctInquiryErrorRecord withText(String text) {
        return new AcctInquiryErrorRecord(record.withText("MQ-APPL-RETURN-MESSAGE", text));
    }

    public AcctInquiryErrorRecord withQueueName(String queueName) {
        return new AcctInquiryErrorRecord(record.withText("MQ-APPL-QUEUE-NAME", queueName));
    }

    public AcctInquiryErrorRecord withStep(String step) {
        return new AcctInquiryErrorRecord(record.withText("MQ-ERROR-PARA", step));
    }

    /**
     * Trigger-read failure (COACCT01.cbl:199-205): step 'CICS RETREIVE' and STRING 'RESP: ' WS-CICS-RESP1-CD-D
     * WS-CICS-RESP2-CD-D 'END'. RESP2 is moved onto itself instead of into its display field (line 202), so the
     * second 8 digits stay at their initial zero; RESP1 loses its sign in PIC 9(08).
     */
    @BusinessRule("BR-COACCT01-002")
    public AcctInquiryErrorRecord withTriggerFailure(long resp1) {
        String resp1Display = digits(RESPONSE_DISPLAY, resp1);
        String resp2Display = digits(RESPONSE_DISPLAY, 0);
        return withStep(TRIGGER_STEP).withText("RESP: " + resp1Display + resp2Display + "END");
    }

    /**
     * Unexpected ACCTDAT response (COACCT01.cbl:437-445): the file response codes go into the MQ code fields and the
     * queue-name field gets the request queue, not the file; the 28-character text is cut to 25.
     */
    @BusinessRule("BR-COACCT01-015")
    public AcctInquiryErrorRecord withFileReadFailure(String requestQueueName) {
        return withQueueName(requestQueueName).withText(FILE_READ_FAILED);
    }

    /** The 113 characters DISPLAY shows. */
    public String text() {
        return new String(record.toBytes(), AcctInquiryMessageArea.CHARSET);
    }

    /** MOVE MQ-ERR-DISPLAY TO ERROR-MESSAGE PIC X(1000): the record, space-padded (COACCT01.cbl:504). */
    @BusinessRule({"BR-COACCT01-018", "BR-COACCT01-019"})
    public String message() {
        return AcctInquiryMessageArea.fill(text());
    }

    private static String digits(PicNumber pic, long value) {
        byte[] encoded = ZonedDecimal.encode(pic.store(BigDecimal.valueOf(value), CobolRounding.TRUNCATION).amount(), pic,
                AcctInquiryMessageArea.ZONED, ZonedDecimal.SignPosition.TRAILING);
        return new String(encoded, AcctInquiryMessageArea.CHARSET);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof AcctInquiryErrorRecord other && other.record.equals(record);
    }

    @Override
    public int hashCode() {
        return record.hashCode();
    }

    @Override
    public String toString() {
        return text();
    }
}
