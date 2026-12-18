package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.typelist.domain.Conversation;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;

/** 9999-FORMAT-DB2-MESSAGE with the action text the calling paragraph moved to WS-DB2-CURRENT-ACTION. */
final class Db2Messages {

    /**
     * WS-DSNTIAC-MESG-LEN after INITIALIZE WS-MISC-STORAGE: the INCLUDE CSDB2RWY sits inside WS-MISC-STORAGE, so its
     * VALUE +720 is replaced by zero before every call (open question in MIGRATION_NOTES.md).
     */
    static final int MESSAGE_AREA_LENGTH = 0;

    private final SqlMessageFormatter formatter;

    Db2Messages(SqlMessageFormatter formatter) {
        this.formatter = formatter;
    }

    @BusinessRule("BR-COTRTLIC-036")
    Conversation format(Conversation c, String action, SqlOutcome outcome) {
        return c.withDb2Message(c.longMessage().stringInto(action, outcome.sqlcode(),
                formatter.format(outcome, MESSAGE_AREA_LENGTH, SqlMessageFormatter.LINE_LENGTH)));
    }

    /** IF WS-RETURN-MSG-OFF MOVE ... TO WS-DB2-CURRENT-ACTION PERFORM 9999-FORMAT-DB2-MESSAGE END-IF. */
    @BusinessRule("BR-COTRTLIC-035")
    Conversation formatIfOff(Conversation c, String action, SqlOutcome outcome) {
        return c.message().isOff() ? format(c, action, outcome) : c;
    }
}
