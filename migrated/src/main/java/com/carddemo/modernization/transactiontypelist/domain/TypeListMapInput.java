package com.carddemo.modernization.transactiontypelist.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The input fields of map CTRTLIA that COTRTLIC reads after RECEIVE MAP (COTRTLIC.cbl:937-953; BMS
 * app/app-transaction-type-db2/bms/COTRTLI.bms): TRTYPEI X(2), TRDESCI X(50) and, per list row, TRTSELI X(1),
 * TRTTYPI X(2), TRTYPDI X(50). Values keep their map widths; a field that came back empty holds LOW-VALUES.
 * The map's 8th row is never read (BR-COTRTLIC-029), so only 7 rows are carried.
 */
public record TypeListMapInput(String trtypei, String trdesci, List<Row> rows) {

    /** One list row of the map. */
    public record Row(String trtseli, String trttypi, String trtypdi) {

        public Row {
            if (trtseli == null || trtseli.length() != 1 || trttypi == null || trttypi.length() != 2 || trtypdi == null
                    || trtypdi.length() != TypeListRow.DESCRIPTION_LENGTH) {
                throw new IllegalArgumentException("map row fields are 1, 2 and 50 characters");
            }
        }

        public static Row of(String select, String type, String description) {
            return new Row(TypeListText.pad(select, 1), TypeListText.pad(type, 2), TypeListText.pad(description, TypeListRow.DESCRIPTION_LENGTH));
        }
    }

    public TypeListMapInput {
        if (trtypei == null || trtypei.length() != 2 || trdesci == null || trdesci.length() != TypeListRow.DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("filter fields are 2 and 50 characters");
        }
        if (rows == null || rows.size() != TypeListCommarea.PAGE_SIZE) {
            throw new IllegalArgumentException("the map input has " + TypeListCommarea.PAGE_SIZE + " list rows");
        }
        rows = Collections.unmodifiableList(new ArrayList<>(rows));
    }

    /** A map whose every field came back empty. */
    public static TypeListMapInput empty() {
        Row row = new Row(TypeListText.lowValues(1), TypeListText.lowValues(2), TypeListText.lowValues(TypeListRow.DESCRIPTION_LENGTH));
        return new TypeListMapInput(TypeListText.lowValues(2), TypeListText.lowValues(TypeListRow.DESCRIPTION_LENGTH),
                Collections.nCopies(TypeListCommarea.PAGE_SIZE, row));
    }

    public Row row(int index1) {
        return rows.get(index1 - 1);
    }
}
