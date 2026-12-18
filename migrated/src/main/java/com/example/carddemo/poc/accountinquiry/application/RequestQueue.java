package com.example.carddemo.poc.accountinquiry.application;

import java.time.Duration;

/**
 * The request queue named in the trigger: opened for shared input saving all context, read under syncpoint with
 * conversion and a wait (COACCT01.cbl:226-232, 334-350).
 */
public interface RequestQueue {

    MqOutcome open(String queueName);

    GetResult receive(Duration waitInterval);

    MqOutcome close();
}
