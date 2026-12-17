package com.example.modernization.poc.cotrtlic;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Output side of BMS map CTRTLIA (bms/COTRTLI.bms, cpy-bms/COTRTLI.cpy). Values are the symbolic
 * map output fields; LOW-VALUES are not transmitted, so they render as blanks. Attribute and
 * colour overrides are rendered as {@code <FIELD>.attr} (PROT, UNPROT or ASKIP) and
 * {@code <FIELD>.color} (DEFAULT = the colour defined in the map), and the symbolic cursor
 * (length -1) as {@code CURSOR}: the first flagged field in map order.
 */
final class CotrtlicMap {

    static final String PROT = "PROT";
    static final String UNPROT = "UNPROT";
    static final String ASKIP = "ASKIP";
    static final String DEFAULT = "DEFAULT";
    static final String RED = "RED";
    static final String BLUE = "BLUE";
    static final String NEUTRAL = "NEUTRAL";
    static final String DARK = "DARK";

    /** Output fields in map order with their lengths. */
    static final Map<String, Integer> WIDTHS = new LinkedHashMap<>();
    /** BMS-defined protection of the fields whose attribute the program can change. */
    static final Map<String, String> MAP_ATTRIBUTES = new LinkedHashMap<>();
    /** Fields whose colour the program can change. */
    static final Set<String> COLOURED = new LinkedHashSet<>();

    static {
        WIDTHS.put("TRNNAME", 4);
        WIDTHS.put("TITLE01", 40);
        WIDTHS.put("CURDATE", 8);
        WIDTHS.put("PGMNAME", 8);
        WIDTHS.put("TITLE02", 40);
        WIDTHS.put("CURTIME", 8);
        WIDTHS.put("PAGENO", 3);
        WIDTHS.put("TRTYPE", 2);
        WIDTHS.put("TRDESC", 50);
        MAP_ATTRIBUTES.put("TRTYPE", UNPROT);
        MAP_ATTRIBUTES.put("TRDESC", UNPROT);
        COLOURED.add("TRTYPE");
        COLOURED.add("TRDESC");
        for (int i = 1; i <= CotrtlicState.ROWS; i++) {
            WIDTHS.put("TRTSEL" + i, 1);
            WIDTHS.put("TRTTYP" + i, 2);
            WIDTHS.put("TRTYPD" + i, 50);
            MAP_ATTRIBUTES.put("TRTSEL" + i, PROT);
            MAP_ATTRIBUTES.put("TRTYPD" + i, UNPROT);
            COLOURED.add("TRTSEL" + i);
            COLOURED.add("TRTTYP" + i);
            COLOURED.add("TRTYPD" + i);
        }
        WIDTHS.put("TRTSELA", 1);
        WIDTHS.put("TRTTYPA", 2);
        WIDTHS.put("TRTDSCA", 50);
        WIDTHS.put("INFOMSG", 45);
        WIDTHS.put("ERRMSG", 78);
        COLOURED.add("INFOMSG");
    }

    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, String> attributes = new LinkedHashMap<>();
    private final Map<String, String> colours = new LinkedHashMap<>();
    private final Set<String> cursor = new LinkedHashSet<>();

    /** MOVE LOW-VALUES TO CTRTLIAO. */
    void lowValues() {
        values.clear();
        attributes.clear();
        colours.clear();
        cursor.clear();
    }

    void put(String field, String value) {
        values.put(field, value);
    }

    void attribute(String field, String attribute) {
        attributes.put(field, attribute);
    }

    void colour(String field, String colour) {
        colours.put(field, colour);
    }

    /** MOVE -1 TO &lt;field&gt;L. */
    void cursor(String field) {
        cursor.add(field);
    }

    LinkedHashMap<String, String> render() {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        WIDTHS.forEach((name, width) -> {
            String v = values.get(name);
            out.put(name, v == null ? CobolText.spaces(width)
                    : CobolText.x(v.replace(CobolText.LOW, ' '), width));
        });
        MAP_ATTRIBUTES.forEach((name, def) -> out.put(name + ".attr", attributes.getOrDefault(name, def)));
        for (String name : COLOURED) {
            out.put(name + ".color", colours.getOrDefault(name, DEFAULT));
        }
        String at = "TRTYPE";
        for (String name : WIDTHS.keySet()) {
            if (cursor.contains(name)) {
                at = name;
                break;
            }
        }
        out.put("CURSOR", at);
        return out;
    }
}
