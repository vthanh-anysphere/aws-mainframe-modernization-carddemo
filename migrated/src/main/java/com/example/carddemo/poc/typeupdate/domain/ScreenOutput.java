package com.example.carddemo.poc.typeupdate.domain;

/**
 * The output symbolic map CTRTUPAO (app/app-transaction-type-db2/cpy-bms/COTRTUP.cpy:109-200) as SEND MAP receives
 * it: data fields at their BMS widths, LOW-VALUES included (a LOW-VALUES field or attribute leaves the map's own
 * definition in place), the attribute and colour bytes the program sets, and the field that gets the cursor.
 * FKEY06 is never set by the program, so its attribute is always {@link Attribute#MAP_DEFAULT}.
 */
public record ScreenOutput(String title01, String title02, String trnname, String pgmname, String curdate, String curtime,
                           MapField trtypcd, MapField trtydsc, MapField infomsg, String errmsg,
                           Attribute fkeys, Attribute fkey04, Attribute fkey05, Attribute fkey06, Attribute fkey12,
                           Cursor cursor) {

    public static final int INFOMSG_LENGTH = 45;
    public static final int ERRMSG_LENGTH = 78;

    /**
     * The DFHBMSCA constants the program moves; their byte values are in IBM's DFHBMSCA copybook, which the export
     * does not contain, so the terminal adapter maps these names.
     */
    public enum Attribute { MAP_DEFAULT, DFHBMPRF, DFHBMFSE, DFHBMDAR, DFHBMASB }

    public enum Color { MAP_DEFAULT, DFHRED }

    /** MOVE -1 TO TRTYPCDL / TRTYDSCL with SEND MAP ... CURSOR. */
    public enum Cursor { TRTYPCD, TRTYDSC }

    public record MapField(String value, Attribute attribute, Color color) {
    }
}
