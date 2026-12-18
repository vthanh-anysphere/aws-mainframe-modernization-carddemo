package com.example.carddemo.poc.typelist.domain;

import java.util.List;

/**
 * The fields of map CTRTLIA (CTRTLIAO) that COTRTLIC sets before SEND MAP; every other field keeps the map's
 * initial value. Widths follow app/app-transaction-type-db2/cpy-bms/COTRTLI.cpy: titles X(40), TRNNAME X(4),
 * PGMNAME X(8), CURDATE and CURTIME X(8), PAGENO X(3), INFOMSG X(45), ERRMSG X(78).
 */
public record ListScreenOutput(String title01, String title02, String tranName, String programName,
                               String currentDate, String currentTime, String pageNumber,
                               ScreenField typeFilter, ScreenField descFilter, List<ScreenRowOutput> rows,
                               ScreenField infoMessage, String errorMessage) {

    public ListScreenOutput {
        rows = List.copyOf(rows);
    }
}
