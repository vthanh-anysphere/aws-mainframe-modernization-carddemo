package com.example.carddemo.poc.typelist.adapter.legacy;

import com.example.carddemo.poc.typelist.application.SqlMessageFormatter;
import com.example.carddemo.poc.typelist.domain.FormattedSqlText;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;

/**
 * Stand-in for DSNTIAC: return code 0 and the database's own diagnostic text. The Db2 wording is not in the export,
 * so it is not imitated (open question in MIGRATION_NOTES.md).
 */
public final class DiagnosticSqlMessageFormatter implements SqlMessageFormatter {

    @Override
    public FormattedSqlText format(SqlOutcome outcome, int messageAreaLength, int lineLength) {
        return new FormattedSqlText(0, outcome.diagnostics());
    }
}
