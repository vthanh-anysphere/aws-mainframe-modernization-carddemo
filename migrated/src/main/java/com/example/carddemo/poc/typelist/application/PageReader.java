package com.example.carddemo.poc.typelist.application;

import com.example.carddemo.platform.cobol.Alphanumeric;
import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.poc.typelist.domain.Aid;
import com.example.carddemo.poc.typelist.domain.Conversation;
import com.example.carddemo.poc.typelist.domain.CursorFilter;
import com.example.carddemo.poc.typelist.domain.CursorPage;
import com.example.carddemo.poc.typelist.domain.Indicator;
import com.example.carddemo.poc.typelist.domain.ListRow;
import com.example.carddemo.poc.typelist.domain.ListState;
import com.example.carddemo.poc.typelist.domain.ReturnMessage;
import com.example.carddemo.poc.typelist.domain.SqlOutcome;
import com.example.carddemo.shared.domain.TransactionType;
import java.util.Optional;

/** 8000-READ-FORWARD and 8100-READ-BACKWARDS (COTRTLIC.cbl:1603-1799) over the two cursors. */
final class PageReader {

    /** Seven rows for the page and one look-ahead fetch for 'next page exists'. */
    static final int FORWARD_FETCHES = ListState.MAX_SCREEN_LINES + 1;

    private final TransactionTypeList table;
    private final Db2Messages messages;

    PageReader(TransactionTypeList table, Db2Messages messages) {
        this.table = table;
        this.messages = messages;
    }

    @BusinessRule({"BR-COTRTLIC-008", "BR-COTRTLIC-009", "BR-COTRTLIC-014", "BR-COTRTLIC-015", "BR-COTRTLIC-020",
            "BR-COTRTLIC-021", "BR-COTRTLIC-037"})
    Conversation readForward(Conversation start, String startKey) {
        Conversation c = start.with(start.state().withRowsCleared());
        CursorPage page = table.readForward(startKey, CursorFilter.of(c.edits()), FORWARD_FETCHES);
        if (!page.open().isSuccess()) {
            return messages.formatIfOff(c.withDb2Error(), "C-TR-TYPE-FORWARD Open", page.open());
        }
        int rowNumber = 0;
        ListState state = c.state().withNextPage(Indicator.YES);
        boolean pf8 = c.aid() == Aid.PFK08;
        for (int fetch = 1; ; fetch++) {
            Optional<TransactionType> row = page.fetch(fetch);
            if (row.isPresent()) {
                rowNumber++;
                state = state.withRow(rowNumber, listRow(row.get()));
                if (rowNumber == 1) {
                    state = state.withFirstTrCode(row.get().code());
                    if (state.screenNum() == 0) {
                        state = state.withScreenNum(1);
                    }
                }
                if (rowNumber == ListState.MAX_SCREEN_LINES) {
                    state = state.withLastTrCode(row.get().code());
                    c = lookAhead(c.with(state), page, fetch + 1, pf8);
                    break;
                }
            } else {
                SqlOutcome end = page.end();
                if (end.isNotFound()) {
                    state = state.withNextPage(Indicator.NO).withLastTrCode(Alphanumeric.spaces(ListRow.CODE_LENGTH));
                    ReturnMessage message = c.message();
                    if (message.isOff() && pf8) {
                        message = message.overwrite(ReturnMessage.NO_MORE_RECORDS);
                    }
                    if (state.screenNum() == 1 && rowNumber == 0) {
                        message = message.overwrite(ReturnMessage.NO_RECORDS_FOUND);
                    }
                    c = c.with(state).with(message);
                } else {
                    c = messages.formatIfOff(c.with(state).withDb2Error(), "C-TR-TYPE-FORWARD close", end);
                }
                break;
            }
        }
        if (!page.close().isSuccess()) {
            c = messages.formatIfOff(c.withDb2Error(), "C-TR-TYPE-FORWARD close", page.close());
        }
        return c;
    }

    /** The eighth FETCH: it only decides whether a next page exists; its error is reported but is not a Db2 error. */
    private Conversation lookAhead(Conversation c, CursorPage page, int fetch, boolean pf8) {
        Optional<TransactionType> next = page.fetch(fetch);
        if (next.isPresent()) {
            return c.with(c.state().withNextPage(Indicator.YES).withLastTrCode(next.get().code()));
        }
        SqlOutcome end = page.end();
        if (end.isNotFound()) {
            Conversation out = c.with(c.state().withNextPage(Indicator.NO));
            return out.message().isOff() && pf8 ? out.with(out.message().overwrite(ReturnMessage.NO_MORE_RECORDS)) : out;
        }
        return messages.formatIfOff(c, "C-TR-TYPE-FORWARD fetch", end);
    }

    /**
     * Fills rows 7 down to 1 from the backward cursor. Every fetch that does not return a row, +100 included, is a
     * Db2 error, so fewer than seven earlier rows show as one (BR-COTRTLIC-018). A failed OPEN does not stop the
     * fetches.
     */
    @BusinessRule({"BR-COTRTLIC-017", "BR-COTRTLIC-018", "BR-COTRTLIC-037"})
    Conversation readBackward(Conversation start, String startKey) {
        ListState state = start.state().withRowsCleared().withLastTrCode(start.state().firstTrCode()).withNextPage(Indicator.YES);
        Conversation c = start.with(state);
        CursorPage page = table.readBackward(startKey, CursorFilter.of(c.edits()), ListState.MAX_SCREEN_LINES);
        if (!page.open().isSuccess()) {
            c = messages.formatIfOff(c.withDb2Error(), "C-TR-TYPE-BACKWARD Open", page.open());
        }
        int rowNumber = ListState.MAX_SCREEN_LINES;
        for (int fetch = 1; ; fetch++) {
            Optional<TransactionType> row = page.fetch(fetch);
            if (row.isEmpty()) {
                c = messages.formatIfOff(c.withDb2Error(), "Error on fetch Cursor C-TR-TYPE-BACKWARD", page.end());
                break;
            }
            ListState s = c.state().withRow(rowNumber, listRow(row.get()));
            rowNumber--;
            if (rowNumber == 0) {
                c = c.with(s.withFirstTrCode(row.get().code()));
                break;
            }
            c = c.with(s);
        }
        if (!page.close().isSuccess()) {
            c = messages.formatIfOff(c.withDb2Error(), "C-TR-TYPE-BACKWARD close", page.close());
        }
        return c;
    }

    /** MOVE DCL-TR-DESCRIPTION-TEXT: the VARCHAR text area was initialized to spaces, so short values come back padded. */
    private static ListRow listRow(TransactionType row) {
        return new ListRow(row.code(), Alphanumeric.move(row.description(), ListRow.DESCRIPTION_LENGTH));
    }
}
