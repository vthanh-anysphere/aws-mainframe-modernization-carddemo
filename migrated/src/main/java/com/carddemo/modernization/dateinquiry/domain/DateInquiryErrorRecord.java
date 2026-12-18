package com.carddemo.modernization.dateinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.FixedRecord;
import com.carddemo.modernization.platform.cobol.PicNumber;
import com.carddemo.modernization.platform.cobol.RecordLayout;
import com.carddemo.modernization.platform.cobol.ZonedDecimal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * MQ-ERR-DISPLAY (CODATE01.cbl:58-67), the 113-character error record. It is initialised once per run
 * (CODATE01.cbl:134) and then every queue operation moves its completion and reason codes into it, so a field the
 * failing step does not set keeps the value of the last operation that did. Each change returns a new record.
 */
@BusinessRule("BR-CODATE01-015")
public final class DateInquiryErrorRecord {

    /** 'CICS RETRIEVE', CODATE01.cbl:149. */
    public static final String RETRIEVE_STEP = "CICS RETRIEVE";
    /** CODATE01.cbl:268. */
    public static final String ERROR_QUEUE_OPEN_FAILED = "ERR MQOPEN ERR";
    /** CODATE01.cbl:199. */
    public static final String INPUT_QUEUE_OPEN_FAILED = "INP MQOPEN ERR";
    /** CODATE01.cbl:233. */
    public static final String REPLY_QUEUE_OPEN_FAILED = "OUT MQOPEN ERR";
    /** CODATE01.cbl:334, with its trailing colon. */
    public static final String REQUEST_READ_FAILED = "INP MQGET ERR:";
    /** CODATE01.cbl:400 and 437. */
    public static final String PUT_FAILED = "MQPUT ERR";
    /** CODATE01.cbl:475, 497 and 520. */
    public static final String CLOSE_FAILED = "MQCLOSE ERR";

    /** MQ-ERR-DISPLAY: 25 + 2 + 25 + 2 + 2 + 2 + 5 + 2 + 48 = 113 bytes; the FILLERs are VALUE SPACES. */
    public static final RecordLayout LAYOUT = RecordLayout.builder("MQ-ERR-DISPLAY", 113, StandardCharsets.ISO_8859_1,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("MQ-ERROR-PARA", 0, 25)
            .alphanumeric("MQ-APPL-RETURN-MESSAGE", 27, 25)
            .display("MQ-APPL-CONDITION-CODE", 54, "9(02)")
            .display("MQ-APPL-REASON-CODE", 58, "9(05)")
            .alphanumeric("MQ-APPL-QUEUE-NAME", 65, 48)
            .build();

    private static final PicNumber CONDITION_CODE = PicNumber.of("9(02)");
    private static final PicNumber REASON_CODE = PicNumber.of("9(05)");
    /** WS-CICS-RESP1-CD-D / WS-CICS-RESP2-CD-D PIC 9(08), CODATE01.cbl:29-30. */
    private static final PicNumber RESP_DISPLAY = PicNumber.of("9(08)");

    private final FixedRecord fields;

    private DateInquiryErrorRecord(FixedRecord fields) {
        this.fields = fields;
    }

    /** INITIALIZE MQ-ERR-DISPLAY: spaces in the text fields, zeros in the code fields. */
    public static DateInquiryErrorRecord initial() {
        return new DateInquiryErrorRecord(LAYOUT.blank());
    }

    /**
     * MOVE MQ-CONDITION-CODE / MQ-REASON-CODE (S9(09) BINARY) to the PIC 9(02) / 9(05) fields: the sign is dropped
     * and only the low-order digits are kept (suspected defect, reproduced).
     */
    public DateInquiryErrorRecord withCodes(long completionCode, long reasonCode) {
        FixedRecord r = fields
                .withMoney("MQ-APPL-CONDITION-CODE", CONDITION_CODE.store(BigDecimal.valueOf(completionCode), CobolRounding.TRUNCATION))
                .withMoney("MQ-APPL-REASON-CODE", REASON_CODE.store(BigDecimal.valueOf(reasonCode), CobolRounding.TRUNCATION));
        return new DateInquiryErrorRecord(r);
    }

    /** The WHEN OTHER branch of every queue call: codes, queue name and error text. */
    public DateInquiryErrorRecord failed(long completionCode, long reasonCode, String queueName, String returnMessage) {
        FixedRecord r = withCodes(completionCode, reasonCode).fields
                .withText("MQ-APPL-QUEUE-NAME", queueName)
                .withText("MQ-APPL-RETURN-MESSAGE", returnMessage);
        return new DateInquiryErrorRecord(r);
    }

    /**
     * The trigger-read failure (CODATE01.cbl:149-154): step 'CICS RETRIEVE' and
     * STRING 'RESP: ' WS-CICS-RESP1-CD-D WS-CICS-RESP2-CD-D 'END' into the 25-character text. Line 151 moves
     * WS-CICS-RESP2-CD onto itself, so the display field keeps its VALUE ZERO and {@code resp2} never shows
     * (suspected defect, reproduced). Codes and queue name are left as they were.
     */
    @BusinessRule("BR-CODATE01-002")
    public DateInquiryErrorRecord triggerFailed(long resp, long resp2) {
        String resp1Digits = digits(RESP_DISPLAY.store(BigDecimal.valueOf(resp), CobolRounding.TRUNCATION).amount(), 8);
        String resp2Digits = digits(BigDecimal.ZERO, 8);
        FixedRecord r = fields
                .withText("MQ-ERROR-PARA", RETRIEVE_STEP)
                .withText("MQ-APPL-RETURN-MESSAGE", "RESP: " + resp1Digits + resp2Digits + "END");
        return new DateInquiryErrorRecord(r);
    }

    /** DISPLAY MQ-ERR-DISPLAY: the 113 characters. */
    public String text() {
        return new String(fields.toBytes(), LAYOUT.charset());
    }

    /** MOVE MQ-ERR-DISPLAY TO ERROR-MESSAGE, then to MQ-BUFFER: the record padded with spaces to 1,000 bytes. */
    @BusinessRule("BR-CODATE01-014")
    public String payload() {
        return DateInquiryReplyText.padToMessage(text());
    }

    public String field(String name) {
        return fields.text(name);
    }

    private static String digits(BigDecimal value, int width) {
        String plain = value.toBigInteger().toString();
        return "0".repeat(Math.max(0, width - plain.length())) + plain;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof DateInquiryErrorRecord other && other.fields.equals(fields);
    }

    @Override
    public int hashCode() {
        return fields.hashCode();
    }

    @Override
    public String toString() {
        return text();
    }
}
