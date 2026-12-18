package com.example.carddemo.poc.typelist.domain;

/**
 * What the DSNTIAC call leaves behind (CSDB2RPY.cpy:57-64): its RETURN-CODE and the formatted text it wrote into
 * WS-DSNTIAC-FMTD-TEXT (10 lines of 72 characters).
 */
public record FormattedSqlText(int returnCode, String text) {

    public FormattedSqlText {
        if (text == null) {
            throw new IllegalArgumentException("text may be empty but not null");
        }
    }
}
