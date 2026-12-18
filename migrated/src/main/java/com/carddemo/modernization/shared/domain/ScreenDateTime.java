package com.carddemo.modernization.shared.domain;

import java.time.LocalDateTime;

/**
 * The display forms of WS-DATE-TIME (app/cpy/CSDAT01Y.cpy) built from a clock value the caller supplies:
 * WS-CURDATE-MM-DD-YY (MM/DD/YY) and WS-CURTIME-HH-MM-SS (HH:MM:SS).
 */
public record ScreenDateTime(String mmDdYy, String hhMmSs) {

    public static ScreenDateTime of(LocalDateTime now) {
        String date = two(now.getMonthValue()) + "/" + two(now.getDayOfMonth()) + "/" + two(now.getYear() % 100);
        String time = two(now.getHour()) + ":" + two(now.getMinute()) + ":" + two(now.getSecond());
        return new ScreenDateTime(date, time);
    }

    private static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }
}
