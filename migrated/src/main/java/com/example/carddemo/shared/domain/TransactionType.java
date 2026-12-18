package com.example.carddemo.shared.domain;

/**
 * A row of Db2 CARDDEMO.TRANSACTION_TYPE, host structure DCLTRANSACTION-TYPE (app/app-transaction-type-db2/dcl/DCLTRTYP.dcl).
 * The code is CHAR(2) and is kept exactly as received, blanks included; the description is VARCHAR(50) and keeps
 * trailing spaces, because the legacy programs store all 50 characters of their input field.
 */
public record TransactionType(String code, String description) {

    public static final int CODE_LENGTH = 2;
    public static final int DESCRIPTION_MAX = 50;

    public TransactionType {
        if (code == null || code.length() != CODE_LENGTH) {
            throw new IllegalArgumentException("TR_TYPE is CHAR(2): '" + code + "'");
        }
        if (description == null || description.length() > DESCRIPTION_MAX) {
            throw new IllegalArgumentException("TR_DESCRIPTION is VARCHAR(50): " + (description == null ? "null" : description.length()));
        }
    }
}
