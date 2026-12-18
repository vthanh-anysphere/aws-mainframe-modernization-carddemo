package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The attention key of the key press (EIBAID) and its stored form CCARD-AID (app/cpy/CVCRD01Y.cpy). {@link #OTHER}
 * is any AID that YYYY-STORE-PFKEY does not name (CCARD-AID then stays as INITIALIZE left it: spaces).
 */
public enum TypeUpdateKey {
    ENTER, CLEAR, PA1, PA2,
    PF1, PF2, PF3, PF4, PF5, PF6, PF7, PF8, PF9, PF10, PF11, PF12,
    PF13, PF14, PF15, PF16, PF17, PF18, PF19, PF20, PF21, PF22, PF23, PF24,
    OTHER;

    /** YYYY-STORE-PFKEY (app/cpy/CSSTRPFY.cpy:17-82): PF13-PF24 are stored as PF1-PF12. */
    @BusinessRule("BR-COTRTUPC-004")
    public TypeUpdateKey stored() {
        int pf = ordinal() - PF1.ordinal();
        if (pf >= 12 && pf < 24) {
            return values()[PF1.ordinal() + pf - 12];
        }
        return this;
    }
}
