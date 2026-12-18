package com.carddemo.modernization.accountinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * REQUEST-MSG-COPY (COACCT01.cbl:109-112): WS-FUNC PIC X(04), WS-KEY PIC 9(11), WS-FILLER PIC X(985), filled by
 * MOVE REQUEST-MESSAGE TO REQUEST-MSG-COPY from the whole 1,000-byte buffer. Both fields are kept exactly as
 * received, because the replies echo the raw characters.
 */
public record AcctInquiryRequest(String function, String accountKey) {

    /** The function code COACCT01 serves (COACCT01.cbl:393). */
    public static final String INQUIRE_ACCOUNT = "INQA";

    static final int FUNCTION_LENGTH = 4;
    static final int KEY_LENGTH = 11;

    public AcctInquiryRequest {
        if (function == null || function.length() != FUNCTION_LENGTH || accountKey == null || accountKey.length() != KEY_LENGTH) {
            throw new IllegalArgumentException("WS-FUNC is 4 characters and WS-KEY is 11");
        }
    }

    /** Bytes 1-4 are the function and bytes 5-15 the account number; bytes 16-1000 are ignored. */
    @BusinessRule("BR-COACCT01-009")
    public static AcctInquiryRequest from(AcctInquiryReceiveBuffer buffer) {
        String area = buffer.content();
        return new AcctInquiryRequest(area.substring(0, FUNCTION_LENGTH), area.substring(FUNCTION_LENGTH, FUNCTION_LENGTH + KEY_LENGTH));
    }

    /**
     * {@code IF WS-FUNC = 'INQA' AND WS-KEY > ZEROES} (COACCT01.cbl:393). WS-KEY is PIC 9(11) filled from raw message
     * bytes without a numeric check; a key holding anything but the digits 0-9 is compiler-dependent in the legacy
     * and is treated here as not greater than zero (OQ-6-1-AcctInquiry).
     */
    @BusinessRule("BR-COACCT01-010")
    public boolean isAccountLookup() {
        return INQUIRE_ACCOUNT.equals(function) && isDigits(accountKey) && Long.parseLong(accountKey) > 0;
    }

    /** MOVE WS-KEY TO WS-CARD-RID-ACCT-ID: the 11-digit key of the ACCTDAT read (COACCT01.cbl:394-399). */
    @BusinessRule("BR-COACCT01-011")
    public long accountNumber() {
        if (!isDigits(accountKey)) {
            throw new IllegalStateException("WS-KEY is not numeric; only a lookup request has an account number");
        }
        return Long.parseLong(accountKey);
    }

    private static boolean isDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }
}
