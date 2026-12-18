package com.carddemo.modernization.accountinquiry.application;

/**
 * An ACCTDAT read that ended with a response other than NORMAL or NOTFND, with the RESP and RESP2 values the store
 * reported. A store that fails without these values throws a plain {@link IllegalStateException} instead.
 */
public final class AcctInquiryFileResponseException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    private final long resp;
    private final long resp2;

    public AcctInquiryFileResponseException(String message, long resp, long resp2) {
        super(message);
        this.resp = resp;
        this.resp2 = resp2;
    }

    public long resp() {
        return resp;
    }

    public long resp2() {
        return resp2;
    }
}
