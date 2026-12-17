package com.example.modernization.poc.cobtupdt;

import com.example.modernization.shared.BusinessRule;
import com.example.modernization.shared.cobol.Pic;

/**
 * WS-INPUT-REC (COBTUPDT.cbl:71-77), the 53-byte INPFILE record: INPUT-REC-TYPE X(1),
 * INPUT-REC-NUMBER X(2), INPUT-REC-DESC X(50).
 */
public record InputRecord(String raw) {

    public static final int LENGTH = 53;

    /**
     * One INPFILE line as a RECFM=F record: a trailing CR is dropped, a short line is blank-padded
     * and a long one truncated to 53 characters. No field is validated.
     */
    @BusinessRule("BR-COBTUPDT-009")
    @BusinessRule("BR-COBTUPDT-013")
    public static InputRecord fromLine(String line) {
        String l = line == null ? "" : line;
        if (l.endsWith("\r")) {
            l = l.substring(0, l.length() - 1);
        }
        return new InputRecord(Pic.x(l, LENGTH));
    }

    @BusinessRule("BR-COBTUPDT-001")
    public char type() {
        return raw.charAt(0);
    }

    @BusinessRule("BR-COBTUPDT-001")
    public String number() {
        return raw.substring(1, 3);
    }

    @BusinessRule("BR-COBTUPDT-001")
    public String description() {
        return raw.substring(3, LENGTH);
    }
}
