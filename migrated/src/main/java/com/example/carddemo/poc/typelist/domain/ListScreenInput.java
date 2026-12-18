package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.Alphanumeric;
import java.util.Collections;
import java.util.List;

/**
 * The input fields of map CTRTLIA (CTRTLIAI) that 1100-RECEIVE-SCREEN reads: TRTYPEI X(2), TRDESCI X(50) and the
 * seven rows. Values are as RECEIVE MAP delivers them, LOW-VALUES included.
 */
public record ListScreenInput(String typeFilter, String descFilter, List<ScreenRowInput> rows) {

    public ListScreenInput {
        rows = List.copyOf(rows);
        if (typeFilter.length() != 2 || descFilter.length() != 50 || rows.size() != ListState.MAX_SCREEN_LINES) {
            throw new IllegalArgumentException("TRTYPEI X(2), TRDESCI X(50) and 7 rows");
        }
    }

    /** A map with every field LOW-VALUES, as when no field was modified or the key sends no data. */
    public static ListScreenInput lowValues() {
        ScreenRowInput row = new ScreenRowInput(Alphanumeric.lowValues(1), Alphanumeric.lowValues(2), Alphanumeric.lowValues(50));
        return new ListScreenInput(Alphanumeric.lowValues(2), Alphanumeric.lowValues(50), Collections.nCopies(ListState.MAX_SCREEN_LINES, row));
    }
}
