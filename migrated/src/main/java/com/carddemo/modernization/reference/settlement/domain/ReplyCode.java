package com.carddemo.modernization.reference.settlement.domain;

/** The return code the transaction puts in its reply area; callers branch on the code, so it is part of the contract. */
public enum ReplyCode {
    OK("00"),
    DECLINED("04"),
    INVALID_TRANSITION("08"),
    NOT_FOUND("12");

    private final String code;

    ReplyCode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
