package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;

/**
 * ABEND-DATA (app/cpy/CSMSG02Y.cpy:21-29): code X(4), culprit X(8), reason X(50), message X(72), each VALUE SPACES.
 * ABEND-ROUTINE sends all 134 bytes to the terminal and abends the task with the code.
 */
public record AbendData(String code, String culprit, String reason, String message) {

    public static final int LENGTH = 4 + 8 + 50 + 72;
    static final String THIS_PROGRAM = "COTRTUPC";

    public AbendData {
        if (code.length() != 4 || culprit.length() != 8 || reason.length() != 50 || message.length() != 72) {
            throw new IllegalArgumentException("ABEND-DATA is X(4) X(8) X(50) X(72)");
        }
    }

    public static AbendData initial() {
        return new AbendData(Alphanumeric.spaces(4), Alphanumeric.spaces(8), Alphanumeric.spaces(50), Alphanumeric.spaces(72));
    }

    /** 2000-DECIDE-ACTION WHEN OTHER (COTRTUPC.cbl:1073-1077). */
    @BusinessRule("BR-COTRTUPC-044")
    public AbendData unexpectedDataScenario() {
        return new AbendData("0001", THIS_PROGRAM, Alphanumeric.spaces(50), Alphanumeric.move("UNEXPECTED DATA SCENARIO", 72));
    }

    /**
     * ABEND-ROUTINE (COTRTUPC.cbl:1675-1682): the default text only replaces a LOW-VALUES message, which the VALUE
     * SPACES initialisation never is, and the code is always overwritten with '9999'.
     */
    @BusinessRule("BR-COTRTUPC-044")
    public AbendData abendRoutine() {
        String text = Alphanumeric.isLowValues(message) ? Alphanumeric.move("UNEXPECTED ABEND OCCURRED.", 72) : message;
        return new AbendData("9999", THIS_PROGRAM, reason, text);
    }

    /** EXEC CICS SEND FROM(ABEND-DATA) LENGTH(LENGTH OF ABEND-DATA). */
    public String sent() {
        return code + culprit + reason + message;
    }
}
