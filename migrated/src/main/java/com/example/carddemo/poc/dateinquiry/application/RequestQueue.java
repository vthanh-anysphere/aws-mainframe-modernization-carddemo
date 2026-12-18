package com.example.carddemo.poc.dateinquiry.application;

import java.time.Duration;

/**
 * The request queue named in the trigger: opened for shared input saving all context, read under syncpoint with
 * conversion and a wait (CODATE01.cbl:175-181, 283-299).
 */
public interface RequestQueue {

    MqOutcome open(String queueName);

    GetResult receive(Duration waitInterval);

    MqOutcome close();
}
