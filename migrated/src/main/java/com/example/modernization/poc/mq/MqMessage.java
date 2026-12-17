package com.example.modernization.poc.mq;

/**
 * One message with the descriptor (MQMD) fields COACCT01 and CODATE01 read or set. Message and
 * correlation ids are opaque 24-byte values carried as strings; {@code null} stands for MQMI-NONE /
 * MQCI-NONE (or a descriptor field never set), whose byte values are in the missing CMQV copybook.
 * {@code format} is symbolic: the programs only ever set {@link #FORMAT_STRING} (MQFMT-STRING).
 */
public record MqMessage(String payload, String messageId, String correlationId, String format, String replyToQueue) {

    /** Symbolic name of MQFMT-STRING; the production adapter maps it to the real format value. */
    public static final String FORMAT_STRING = "MQFMT-STRING";

    public static MqMessage text(String payload, String messageId, String correlationId, String replyToQueue) {
        return new MqMessage(payload, messageId, correlationId, FORMAT_STRING, replyToQueue);
    }
}
