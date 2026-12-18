package com.example.carddemo.poc.dateinquiry.application;

/**
 * The fixed error queue (CODATE01.cbl:243-249). Error records are 1000-character MQFMT-STRING messages put under
 * syncpoint; the legacy program does not set their message or correlation id (open question in MIGRATION_NOTES.md).
 */
public interface ErrorQueue {

    MqOutcome open(String queueName);

    MqOutcome send(String errorRecord);

    MqOutcome close();
}
