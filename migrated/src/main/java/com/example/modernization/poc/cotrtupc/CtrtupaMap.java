package com.example.modernization.poc.cotrtupc;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Symbolic output map CTRTUPAO of mapset COTRTUP (cpy-bms/COTRTUP.cpy, bms/COTRTUP.bms). Data
 * fields start as LOW-VALUES (3100-SCREEN-INIT); attribute and colour bytes are recorded only when
 * the program sets them, otherwise the BMS map default applies.
 */
final class CtrtupaMap {

    enum Field {
        TRNNAME(4, null),
        TITLE01(40, null),
        CURDATE(8, "mm/dd/yy"),
        PGMNAME(8, null),
        TITLE02(40, null),
        CURTIME(8, "hh:mm:ss"),
        TRTYPCD(2, null),
        TRTYDSC(50, null),
        INFOMSG(45, null),
        ERRMSG(78, null),
        FKEYS(21, "ENTER=Process F3=Exit"),
        FKEY04(9, "F4=Delete"),
        FKEY05(8, "F5=Save"),
        FKEY06(6, "F6=Add"),
        FKEY12(10, "F12=Cancel");

        final int length;
        final String initial;

        Field(int length, String initial) {
            this.length = length;
            this.initial = initial;
        }
    }

    static final String DFHBMPRF = "DFHBMPRF";
    static final String DFHBMFSE = "DFHBMFSE";
    static final String DFHBMASB = "DFHBMASB";
    static final String DFHBMDAR = "DFHBMDAR";
    static final String DFHRED = "DFHRED";

    private final EnumMap<Field, String> data = new EnumMap<>(Field.class);
    private final EnumMap<Field, String> attr = new EnumMap<>(Field.class);
    private final EnumMap<Field, String> color = new EnumMap<>(Field.class);
    private Field cursor;

    CtrtupaMap() {
        for (Field f : Field.values()) {
            data.put(f, Cobol.lowValues(f.length));
        }
    }

    void move(Field f, String value) {
        data.put(f, Cobol.x(value, f.length));
    }

    void moveLowValues(Field f) {
        data.put(f, Cobol.lowValues(f.length));
    }

    String get(Field f) {
        return data.get(f);
    }

    void attribute(Field f, String a) {
        attr.put(f, a);
    }

    void color(Field f, String c) {
        color.put(f, c);
    }

    /** MOVE -1 TO xxxL: SEND MAP ... CURSOR puts the cursor on this field. */
    void cursor(Field f) {
        cursor = f;
    }

    /**
     * SEND MAP ... ERASE as displayed: a field whose first byte is LOW-VALUES is not transmitted, so
     * the map's INITIAL text (or blanks) shows; other LOW-VALUES bytes display as blanks. Attribute
     * keys use the symbolic-map suffixes (A attribute, C colour); CURSOR names the cursor field.
     */
    LinkedHashMap<String, String> render() {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        for (Field f : Field.values()) {
            String v = data.get(f);
            String shown;
            if (v.charAt(0) == Cobol.LOW) {
                shown = f.initial == null ? Cobol.spaces(f.length) : Cobol.x(f.initial, f.length);
            } else {
                shown = v.replace(Cobol.LOW, ' ');
            }
            out.put(f.name(), shown);
        }
        for (Map.Entry<Field, String> e : attr.entrySet()) {
            out.put(e.getKey().name() + "A", e.getValue());
        }
        for (Map.Entry<Field, String> e : color.entrySet()) {
            out.put(e.getKey().name() + "C", e.getValue());
        }
        if (cursor != null) {
            out.put("CURSOR", cursor.name());
        }
        return out;
    }
}
