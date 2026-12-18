package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * TTUP-OLD-TTYP-DATA / TTUP-NEW-TTYP-DATA (COTRTUPC.cbl:329-335): a code X(2) and a description X(50), exactly as
 * stored, LOW-VALUES and trailing spaces included.
 */
@BusinessRule("BR-COTRTUPC-001")
public record TypeDetails(String type, String description) {

    public static final int TYPE_LENGTH = 2;
    public static final int DESCRIPTION_LENGTH = 50;

    public TypeDetails {
        if (type.length() != TYPE_LENGTH || description.length() != DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("TTYP-DATA is X(2) X(50)");
        }
    }

    /** INITIALIZE: spaces. */
    public static TypeDetails initialized() {
        return new TypeDetails(Alphanumeric.spaces(TYPE_LENGTH), Alphanumeric.spaces(DESCRIPTION_LENGTH));
    }

    public TypeDetails withType(String value) {
        return new TypeDetails(Alphanumeric.move(value, TYPE_LENGTH), description);
    }

    public TypeDetails withDescription(String value) {
        return new TypeDetails(type, Alphanumeric.move(value, DESCRIPTION_LENGTH));
    }

    /** The 52-byte group compared with {@code EQUAL LOW-VALUES} or {@code EQUAL SPACES}. */
    public boolean isLowValuesOrSpaces() {
        String group = type + description;
        return Alphanumeric.isLowValues(group) || Alphanumeric.isSpaces(group);
    }

    public boolean typeIsLowValuesOrSpaces() {
        return Alphanumeric.isLowValues(type) || Alphanumeric.isSpaces(type);
    }
}
