package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * CCARD-AID PIC X(5) (app/cpy/CVCRD01Y.cpy:3-19) after YYYY-STORE-PFKEY (app/cpy/CSSTRPFY.cpy:17-82).
 * {@link #NONE} is the spaces CC-WORK-AREA holds after INITIALIZE when the AID matches none of the WHENs.
 */
public enum TypeListAid {
    NONE, ENTER, CLEAR, PA1, PA2,
    PFK01, PFK02, PFK03, PFK04, PFK05, PFK06, PFK07, PFK08, PFK09, PFK10, PFK11, PFK12;

    /** PF13-PF24 map onto PF1-PF12. */
    @BusinessRule("BR-COTRTLIC-002")
    public static TypeListAid of(TypeListKey key) {
        return switch (key) {
            case ENTER -> ENTER;
            case CLEAR -> CLEAR;
            case PA1 -> PA1;
            case PA2 -> PA2;
            case PF1, PF13 -> PFK01;
            case PF2, PF14 -> PFK02;
            case PF3, PF15 -> PFK03;
            case PF4, PF16 -> PFK04;
            case PF5, PF17 -> PFK05;
            case PF6, PF18 -> PFK06;
            case PF7, PF19 -> PFK07;
            case PF8, PF20 -> PFK08;
            case PF9, PF21 -> PFK09;
            case PF10, PF22 -> PFK10;
            case PF11, PF23 -> PFK11;
            case PF12, PF24 -> PFK12;
            case OTHER -> NONE;
        };
    }
}
