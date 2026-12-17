package com.example.modernization.poc.mq;

import com.example.modernization.common.Cobol;

final class MqTestSupport {
    static final String ERROR_QUEUE = "CARD.DEMO.ERROR";

    private MqTestSupport() {}

    /** MQ-ERR-DISPLAY as put on the error queue: 113 characters padded to 1000. */
    static String errorRecord(String para, String message, String cond, String reason, String queue) {
        String display = Cobol.pic(para, 25) + "  " + Cobol.pic(message, 25) + "  " + cond + "  " + reason
                + "  " + Cobol.pic(queue, 48);
        return Cobol.pic(display, 1000);
    }

    static String padded(String text) {
        return Cobol.pic(text, 1000);
    }
}
