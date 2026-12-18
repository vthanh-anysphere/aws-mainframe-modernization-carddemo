package com.example.carddemo.poc.typelist.domain;

/** One list row of CTRTLIAO: TRTSELnO X(1), TRTTYPnO X(2), TRTYPDnO X(50) with their attribute and colour bytes. */
public record ScreenRowOutput(ScreenField select, ScreenField code, ScreenField description) {
}
