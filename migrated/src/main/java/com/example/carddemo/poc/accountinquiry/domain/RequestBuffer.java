package com.example.carddemo.poc.accountinquiry.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * MQ-BUFFER PIC X(1000) (app/app-vsam-mq/cbl/COACCT01.cbl:50) between calls. MQGET writes only the bytes of the
 * message it returns and nothing clears the buffer first (COACCT01.cbl:336-345), and 4100-PUT-REPLY moves each
 * reply into it (COACCT01.cbl:466). A request shorter than 1000 characters therefore keeps the tail of the previous
 * reply. Before the first request the content is undefined in the legacy program; it starts as spaces here
 * (assumption recorded in MIGRATION_NOTES.md).
 */
public record RequestBuffer(String content) {

    public static final int LENGTH = 1000;

    public RequestBuffer {
        if (content == null || content.length() != LENGTH) {
            throw new IllegalArgumentException("MQ-BUFFER is PIC X(1000)");
        }
    }

    public static RequestBuffer initial() {
        return new RequestBuffer(" ".repeat(LENGTH));
    }

    /** MQGET with MQ-BUFFER-LENGTH 1000: the message overwrites the start of the buffer, the rest is left as it was. */
    @BusinessRule("BR-COACCT01-004")
    public RequestBuffer receive(String messageBody) {
        if (messageBody.length() > LENGTH) {
            throw new IllegalArgumentException("a message longer than MQ-BUFFER-LENGTH 1000 is the MQ adapter's case (open question)");
        }
        return new RequestBuffer(messageBody + content.substring(messageBody.length()));
    }

    /** MOVE REPLY-MESSAGE TO MQ-BUFFER before MQPUT. */
    public RequestBuffer afterSend(String message) {
        return new RequestBuffer(message);
    }
}
