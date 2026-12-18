package com.example.carddemo.poc.accountinquiry.application;

/**
 * A request as MQGET returns it: the text body (at most 1000 characters, converted, MQGMO-CONVERT) and the
 * descriptor fields the program keeps (COACCT01.cbl:364-372). Message and correlation ids are opaque tokens of the
 * adapter. The reply-to queue is kept because the legacy program saves it, but it is never used (BR-COACCT01-001).
 */
public record RequestMessage(String body, String messageId, String correlationId, String replyToQueue) {
}
