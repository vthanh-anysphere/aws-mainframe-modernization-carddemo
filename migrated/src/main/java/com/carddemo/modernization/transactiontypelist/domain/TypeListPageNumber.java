package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.CobolRounding;
import com.carddemo.modernization.platform.cobol.PicNumber;
import java.math.BigDecimal;

/** Arithmetic on WS-CA-SCREEN-NUM PIC 9(1) without ON SIZE ERROR (COTRTLIC.cbl:403, 770, 784, 1647). */
public final class TypeListPageNumber {

    static final PicNumber PIC = PicNumber.of("9(1)");

    private TypeListPageNumber() {
    }

    /** ADD +1 TO WS-CA-SCREEN-NUM (line 770): 9 + 1 = 10 loses its high-order digit and leaves 0. */
    @BusinessRule("BR-COTRTLIC-021")
    public static int next(int screenNum) {
        return store(screenNum + 1);
    }

    /** SUBTRACT 1 FROM WS-CA-SCREEN-NUM (line 784): the unsigned field drops the sign, so 0 - 1 leaves 1. */
    @BusinessRule({"BR-COTRTLIC-020", "BR-COTRTLIC-021"})
    public static int previous(int screenNum) {
        return store(screenNum - 1);
    }

    private static int store(int value) {
        return PIC.store(BigDecimal.valueOf(value), CobolRounding.TRUNCATION).amount().intValueExact();
    }
}
