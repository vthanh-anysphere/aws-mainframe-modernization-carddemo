package com.example.carddemo.poc.dateinquiry.application;

/** The fixed reply queue, opened for output passing all context (CODATE01.cbl:209-214). */
public interface ReplyQueue {

    MqOutcome open(String queueName);

    MqOutcome send(ReplyMessage reply);

    MqOutcome close();
}
