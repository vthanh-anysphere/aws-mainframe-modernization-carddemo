package com.carddemo.modernization.dateinquiry.adapter.mq;

import com.carddemo.modernization.dateinquiry.application.DateInquiryEnvelope;

/** One call the in-memory transport saw, in order: OPEN-INPUT, OPEN-OUTPUT, GET, PUT, CLOSE, COMMIT, DISPLAY. */
public record DateInquiryMqEvent(String operation, String queue, DateInquiryEnvelope envelope, String payload, boolean ok) {
}
