package com.example.carddemo.poc.dateinquiry.application;

/** The trigger message that started transaction CDRD. */
public interface TriggerSource {

    TriggerResult retrieve();
}
