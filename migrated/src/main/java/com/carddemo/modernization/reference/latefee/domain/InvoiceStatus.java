package com.carddemo.modernization.reference.latefee.domain;

/**
 * The 88-level conditions on the invoice status byte. A code no 88-level names is kept as {@link #OTHER}, and the
 * raw code stays on the invoice, because the legacy program carries it through untouched.
 */
public enum InvoiceStatus {
    OPEN("O"),
    PAID("P"),
    DISPUTED("D"),
    OTHER("");

    private final String code;

    InvoiceStatus(String code) {
        this.code = code;
    }

    public static InvoiceStatus ofCode(String code) {
        for (InvoiceStatus s : values()) {
            if (!s.code.isEmpty() && s.code.equals(code)) {
                return s;
            }
        }
        return OTHER;
    }
}
