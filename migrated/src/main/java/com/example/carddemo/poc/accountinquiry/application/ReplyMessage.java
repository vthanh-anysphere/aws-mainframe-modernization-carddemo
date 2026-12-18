package com.example.carddemo.poc.accountinquiry.application;

/**
 * One 1000-character MQFMT-STRING reply put under syncpoint with the queue manager's CCSID; it carries the request's
 * message id as its message id and the request's correlation id as its correlation id (COACCT01.cbl:466-477).
 */
public record ReplyMessage(String body, String messageId, String correlationId) {
}
