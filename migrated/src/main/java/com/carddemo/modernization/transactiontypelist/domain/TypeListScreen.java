package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Map CTRTLIA as SEND MAP ... CURSOR ERASE FREEKB sends it (COTRTLIC.cbl:1274-1596), field for field.
 *
 * @param trnname TRNNAMEO X(4)
 * @param pgmname PGMNAMEO X(8)
 * @param title01 TITLE01O X(40)
 * @param title02 TITLE02O X(40)
 * @param curdate CURDATEO, MM/DD/YY
 * @param curtime CURTIMEO, HH:MM:SS
 * @param pageno PAGENOO X(3)
 * @param trtype type filter TRTYPE
 * @param trdesc description filter TRDESC
 * @param rows the 7 list rows the program fills (the map's 8th row is never touched)
 * @param infomsg INFOMSG X(45), centred
 * @param errmsg ERRMSGO X(78)
 */
public record TypeListScreen(
        String trnname,
        String pgmname,
        String title01,
        String title02,
        String curdate,
        String curtime,
        String pageno,
        TypeListMapField trtype,
        TypeListMapField trdesc,
        List<Row> rows,
        TypeListMapField infomsg,
        String errmsg) {

    /** One list row: TRTSEL (action), TRTTYP (type code) and TRTYPD (description). */
    public record Row(TypeListMapField trtsel, TypeListMapField trttyp, TypeListMapField trtypd) {
    }

    public TypeListScreen {
        rows = Collections.unmodifiableList(new ArrayList<>(rows));
    }

    public Row row(int index1) {
        return rows.get(index1 - 1);
    }

    /**
     * Where BMS symbolic cursor positioning puts the cursor: the first field, in map order, whose length was set
     * to -1; with none, the map's IC field TRTYPE (COTRTLI.bms:90). See OQ-6-6-TypeList.
     */
    @BusinessRule("BR-COTRTLIC-028")
    public String cursorField() {
        if (trtype.cursor()) {
            return "TRTYPE";
        }
        if (trdesc.cursor()) {
            return "TRDESC";
        }
        for (int i = 1; i <= rows.size(); i++) {
            Row r = row(i);
            if (r.trtsel().cursor()) {
                return "TRTSEL" + i;
            }
            if (r.trttyp().cursor()) {
                return "TRTTYP" + i;
            }
            if (r.trtypd().cursor()) {
                return "TRTYPD" + i;
            }
        }
        return "TRTYPE";
    }
}
