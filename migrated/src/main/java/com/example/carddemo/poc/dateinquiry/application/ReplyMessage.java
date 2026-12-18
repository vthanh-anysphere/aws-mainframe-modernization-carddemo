package com.example.carddemo.poc.dateinquiry.application;

/**
 * One 1000-character MQFMT-STRING reply put under syncpoint with the queue manager's CCSID; it carries the request's
 * message id as its message id and the request's correlation id as its correlation id (CODATE01.cbl:370-381).
 */
public record ReplyMessage(String body, String messageId, String correlationId) {
}
