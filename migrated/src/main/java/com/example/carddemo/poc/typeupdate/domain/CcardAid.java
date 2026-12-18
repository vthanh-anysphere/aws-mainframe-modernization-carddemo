package com.example.carddemo.poc.typeupdate.domain;

/** CCARD-AID PIC X(5) and its 88-level values (app/cpy/CVCRD01Y.cpy:3-19); {@link #NONE} is the INITIALIZEd spaces. */
public enum CcardAid {
    ENTER("ENTER"), CLEAR("CLEAR"), PA1("PA1  "), PA2("PA2  "),
    PFK01("PFK01"), PFK02("PFK02"), PFK03("PFK03"), PFK04("PFK04"), PFK05("PFK05"), PFK06("PFK06"),
    PFK07("PFK07"), PFK08("PFK08"), PFK09("PFK09"), PFK10("PFK10"), PFK11("PFK11"), PFK12("PFK12"),
    NONE("     ");

    private final String value;

    CcardAid(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
