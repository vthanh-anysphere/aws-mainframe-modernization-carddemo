package com.carddemo.modernization.shared.domain;

/** ABEND-DATA (app/cpy/CSMSG02Y.cpy): code X(4), culprit X(8), reason X(50), message X(72). */
public record AbendData(String code, String culprit, String reason, String message) {

    public static AbendData initial() {
        return new AbendData(" ".repeat(4), " ".repeat(8), " ".repeat(50), " ".repeat(72));
    }
}
