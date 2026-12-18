package com.example.carddemo.poc.accountinquiry.application;

/** The trigger message that started transaction CDRA. */
public interface TriggerSource {

    TriggerResult retrieve();
}
