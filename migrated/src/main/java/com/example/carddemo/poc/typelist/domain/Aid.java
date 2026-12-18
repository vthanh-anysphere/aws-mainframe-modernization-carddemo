package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/** CCARD-AID PIC X(5) and its 88-levels (app/cpy/CVCRD01Y.cpy:3-19). */
public enum Aid {
    /** Spaces: INITIALIZE CC-WORK-AREA leaves this when CSSTRPFY matches no key. */
    NONE("     "),
    ENTER("ENTER"), CLEAR("CLEAR"), PA1("PA1  "), PA2("PA2  "),
    PFK01("PFK01"), PFK02("PFK02"), PFK03("PFK03"), PFK04("PFK04"), PFK05("PFK05"), PFK06("PFK06"),
    PFK07("PFK07"), PFK08("PFK08"), PFK09("PFK09"), PFK10("PFK10"), PFK11("PFK11"), PFK12("PFK12");

    private final String value;

    Aid(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    /** YYYY-STORE-PFKEY (app/cpy/CSSTRPFY.cpy:17-79): PF13-PF24 are stored as PF1-PF12. */
    @BusinessRule("BR-COTRTLIC-004")
    public static Aid stored(AttentionKey key) {
        return switch (key) {
            case DFHENTER -> ENTER;
            case DFHCLEAR -> CLEAR;
            case DFHPA1 -> PA1;
            case DFHPA2 -> PA2;
            case DFHPF1, DFHPF13 -> PFK01;
            case DFHPF2, DFHPF14 -> PFK02;
            case DFHPF3, DFHPF15 -> PFK03;
            case DFHPF4, DFHPF16 -> PFK04;
            case DFHPF5, DFHPF17 -> PFK05;
            case DFHPF6, DFHPF18 -> PFK06;
            case DFHPF7, DFHPF19 -> PFK07;
            case DFHPF8, DFHPF20 -> PFK08;
            case DFHPF9, DFHPF21 -> PFK09;
            case DFHPF10, DFHPF22 -> PFK10;
            case DFHPF11, DFHPF23 -> PFK11;
            case DFHPF12, DFHPF24 -> PFK12;
            case OTHER -> NONE;
        };
    }

    /**
     * Lines 574-587: Enter, PF2, PF3, PF7 and PF8 are acted upon, PF10 only while a delete or an update is pending;
     * every other key is processed as Enter.
     */
    @BusinessRule("BR-COTRTLIC-004")
    public Aid accepted(ListState state) {
        boolean valid = this == ENTER || this == PFK02 || this == PFK03 || this == PFK07 || this == PFK08
                || (this == PFK10 && state.deleteRequested()) || (this == PFK10 && state.updateRequested());
        return valid ? this : ENTER;
    }
}
