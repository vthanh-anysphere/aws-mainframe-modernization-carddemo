package com.example.carddemo.poc.dateinquiry.application;

/**
 * A request as MQGET returns it: the text body (at most 1000 characters, converted, MQGMO-CONVERT) and the
 * descriptor fields the program keeps (CODATE01.cbl:313-321). Message and correlation ids are opaque tokens of the
 * adapter. The reply-to queue is kept because the legacy program saves it, but it is never used (BR-CODATE01-001).
 */
public record RequestMessage(String body, String messageId, String correlationId, String replyToQueue) {
}
