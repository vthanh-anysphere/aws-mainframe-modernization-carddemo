package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * EIBAID, named by the DFHAID symbols that app/cpy/CSSTRPFY.cpy:22-77 tests. Their byte values are in IBM's DFHAID
 * copybook, which the export does not contain, so the terminal adapter maps keys to these names, never to bytes.
 * {@link #OTHER} is any attention identifier CSSTRPFY does not test.
 */
public enum AidKey {
    DFHENTER, DFHCLEAR, DFHPA1, DFHPA2,
    DFHPF1, DFHPF2, DFHPF3, DFHPF4, DFHPF5, DFHPF6, DFHPF7, DFHPF8, DFHPF9, DFHPF10, DFHPF11, DFHPF12,
    DFHPF13, DFHPF14, DFHPF15, DFHPF16, DFHPF17, DFHPF18, DFHPF19, DFHPF20, DFHPF21, DFHPF22, DFHPF23, DFHPF24,
    OTHER;

    /**
     * YYYY-STORE-PFKEY (app/cpy/CSSTRPFY.cpy:17-78): PF13-PF24 are stored as PF1-PF12. An untested AID leaves
     * CCARD-AID as INITIALIZE CC-WORK-AREA set it (COTRTUPC.cbl:352), which matches no key.
     */
    @BusinessRule("BR-COTRTUPC-004")
    public CcardAid stored() {
        return switch (this) {
            case DFHENTER -> CcardAid.ENTER;
            case DFHCLEAR -> CcardAid.CLEAR;
            case DFHPA1 -> CcardAid.PA1;
            case DFHPA2 -> CcardAid.PA2;
            case DFHPF1, DFHPF13 -> CcardAid.PFK01;
            case DFHPF2, DFHPF14 -> CcardAid.PFK02;
            case DFHPF3, DFHPF15 -> CcardAid.PFK03;
            case DFHPF4, DFHPF16 -> CcardAid.PFK04;
            case DFHPF5, DFHPF17 -> CcardAid.PFK05;
            case DFHPF6, DFHPF18 -> CcardAid.PFK06;
            case DFHPF7, DFHPF19 -> CcardAid.PFK07;
            case DFHPF8, DFHPF20 -> CcardAid.PFK08;
            case DFHPF9, DFHPF21 -> CcardAid.PFK09;
            case DFHPF10, DFHPF22 -> CcardAid.PFK10;
            case DFHPF11, DFHPF23 -> CcardAid.PFK11;
            case DFHPF12, DFHPF24 -> CcardAid.PFK12;
            case OTHER -> CcardAid.NONE;
        };
    }
}
