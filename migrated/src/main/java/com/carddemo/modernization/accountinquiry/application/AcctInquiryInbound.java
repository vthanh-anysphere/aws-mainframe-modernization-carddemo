package com.carddemo.modernization.accountinquiry.application;

/**
 * One request read from the request queue: its descriptor ids, its reply-to queue (MQMD-REPLYTOQ, saved by the legacy
 * but never used, BR-COACCT01-003) and its data, at most 1,000 single-byte characters.
 */
public record AcctInquiryInbound(AcctInquiryMessageIds ids, String replyToQueue, String payload) {
}
