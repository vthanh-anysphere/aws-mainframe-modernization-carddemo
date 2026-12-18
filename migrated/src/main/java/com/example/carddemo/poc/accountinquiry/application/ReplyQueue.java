package com.example.carddemo.poc.accountinquiry.application;

/** The fixed reply queue, opened for output passing all context (COACCT01.cbl:260-265). */
public interface ReplyQueue {

    MqOutcome open(String queueName);

    MqOutcome send(ReplyMessage reply);

    MqOutcome close();
}
