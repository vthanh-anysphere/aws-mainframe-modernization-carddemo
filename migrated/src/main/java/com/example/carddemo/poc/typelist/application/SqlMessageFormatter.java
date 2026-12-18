package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.poc.typelist.domain.FormattedSqlText;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;

/**
 * Port to DSNTIAC, the Db2 routine that turns the SQLCA into readable lines (CSDB2RPY.cpy:57-64). The program passes
 * the message area with its length halfword and the line length; the reply is DSNTIAC's RETURN-CODE and text.
 */
public interface SqlMessageFormatter {

    /** WS-DSNTIAC-LRECL VALUE +72. */
    int LINE_LENGTH = 72;

    FormattedSqlText format(SqlOutcome outcome, int messageAreaLength, int lineLength);
}
