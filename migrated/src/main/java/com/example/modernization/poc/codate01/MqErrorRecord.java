package com.example.modernization.poc.codate01;

import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.cobol.Pic;

/**
 * MQ-ERR-DISPLAY (app/app-vsam-mq/cbl/CODATE01.cbl:58-67), 113 bytes: step X(25), 2 spaces, return
 * message X(25), 2 spaces, condition code 9(02), 2 spaces, reason code 9(05), 2 spaces, queue X(48).
 * Fields persist between errors within one task; the code fields are refreshed by every MQ call.
 */
final class MqErrorRecord {
    static final int LENGTH = 113;

    private String errorPara = Pic.x("", 25);
    private String returnMessage = Pic.x("", 25);
    private String conditionCode = Pic.nine(0, 2);
    private String reasonCode = Pic.nine(0, 5);
    private String queueName = Pic.x("", 48);

    void errorPara(String v) {
        errorPara = Pic.x(v, 25);
    }

    /** MOVE literal TO MQ-APPL-RETURN-MESSAGE: blank-padded, cut to 25. */
    void returnMessage(String v) {
        returnMessage = Pic.x(v, 25);
    }

    /** MOVE S9(09) BINARY TO 9(02): sign and high-order digits dropped. */
    void conditionCode(int v) {
        conditionCode = Pic.nine(v, 2);
    }

    /** MOVE S9(09) BINARY TO 9(05): sign and high-order digits dropped. */
    void reasonCode(int v) {
        reasonCode = Pic.nine(v, 5);
    }

    void queueName(String v) {
        queueName = Pic.x(v, 48);
    }

    @BusinessRule("BR-CODATE01-009")
    String render() {
        return errorPara + "  " + returnMessage + "  " + conditionCode + "  " + reasonCode + "  " + queueName;
    }
}
