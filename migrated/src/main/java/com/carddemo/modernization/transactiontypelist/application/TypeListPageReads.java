package com.carddemo.modernization.transactiontypelist.application;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.transactiontypelist.domain.TypeListAid;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCommarea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListCriteria;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFetched;
import com.carddemo.modernization.transactiontypelist.domain.TypeListFlag;
import com.carddemo.modernization.transactiontypelist.domain.TypeListLiterals;
import com.carddemo.modernization.transactiontypelist.domain.TypeListMessageArea;
import com.carddemo.modernization.transactiontypelist.domain.TypeListRow;
import com.carddemo.modernization.transactiontypelist.domain.TypeListSqlStatus;
import com.carddemo.modernization.transactiontypelist.domain.TypeListTask;
import java.util.Collections;

/** 8000-READ-FORWARD and 8100-READ-BACKWARDS (COTRTLIC.cbl:1603-1799) over the task's start key and filters. */
final class TypeListPageReads {

    private TypeListPageReads() {
    }

    /**
     * Up to 7 rows from the start key onward, then one look-ahead FETCH to learn whether a next page exists and
     * where it starts. A page-1 read that finds nothing reports 'No records found for this search condition.'.
     */
    @BusinessRule({"BR-COTRTLIC-007", "BR-COTRTLIC-019", "BR-COTRTLIC-021", "BR-COTRTLIC-022", "BR-COTRTLIC-026"})
    static TypeListTask readForward(TypeListTask start, TypeListStore store) {
        TypeListCommarea area = start.programArea().withRows(Collections.nCopies(TypeListCommarea.PAGE_SIZE, TypeListRow.EMPTY));
        TypeListMessageArea msgs = start.messages();
        boolean db2Error = start.db2Error();
        TypeListCriteria criteria = start.edits().filters().criteria();
        TypeListOpened opened = store.openForward(criteria, start.startKey());
        if (!opened.status().isOk()) {
            db2Error = true;
            msgs = msgs.db2IfOff(TypeListLiterals.FORWARD_OPEN, opened.status());
        }
        if (db2Error) {
            return finish(start, area, msgs, true);
        }
        TypeListCursor cursor = opened.cursor();
        boolean pf8 = start.aid() == TypeListAid.PFK08;
        int rowNumber = 0;
        area = area.withNextPageInd(TypeListFlag.YES);
        boolean more = true;
        while (more) {
            TypeListFetched fetched = cursor.fetch();
            TypeListSqlStatus status = fetched.status();
            if (status.isOk()) {
                rowNumber++;
                area = area.withRow(rowNumber, fetched.row());
                if (rowNumber == 1) {
                    area = area.withFirstTrCode(fetched.row().code());
                    if (area.screenNum() == 0) {
                        area = area.withScreenNum(1);
                    }
                }
                if (rowNumber == TypeListCommarea.PAGE_SIZE) {
                    more = false;
                    area = area.withLastTrCode(fetched.row().code());
                    TypeListFetched lookAhead = cursor.fetch();
                    if (lookAhead.status().isOk()) {
                        area = area.withNextPageInd(TypeListFlag.YES).withLastTrCode(lookAhead.row().code());
                    } else if (lookAhead.status().isNotFound()) {
                        area = area.withNextPageInd(TypeListFlag.LOW_VALUES);
                        if (msgs.isOff() && pf8) {
                            msgs = msgs.move(TypeListLiterals.NO_MORE_RECORDS);
                        }
                    } else {
                        // Lines 1681-1691: unlike every other failure, this one does not set WS-DB2-ERROR.
                        msgs = msgs.db2IfOff(TypeListLiterals.FORWARD_FETCH, lookAhead.status());
                    }
                }
            } else if (status.isNotFound()) {
                more = false;
                area = area.withNextPageInd(TypeListFlag.LOW_VALUES).withLastTrCode(fetched.row().code());
                if (msgs.isOff() && pf8) {
                    msgs = msgs.move(TypeListLiterals.NO_MORE_RECORDS);
                }
                if (area.screenNum() == 1 && rowNumber == 0) {
                    msgs = msgs.move(TypeListLiterals.NO_RECORDS_FOUND);
                }
            } else {
                more = false;
                db2Error = true;
                // Line 1712: a failed FETCH of a page row is labelled 'close' (reproduced, BR-COTRTLIC-026).
                msgs = msgs.db2IfOff(TypeListLiterals.FORWARD_CLOSE, status);
            }
        }
        TypeListSqlStatus closed = cursor.close();
        if (!closed.isOk()) {
            db2Error = true;
            msgs = msgs.db2IfOff(TypeListLiterals.FORWARD_CLOSE, closed);
        }
        return finish(start, area, msgs, db2Error);
    }

    /**
     * Up to 7 rows below the current first key, highest first, into rows 7 down to 1. Every SQLCODE other than 0,
     * including +100 when fewer than 7 earlier rows exist, is reported as a fetch error (reproduced,
     * BR-COTRTLIC-020); the open's result is not checked before fetching.
     */
    @BusinessRule({"BR-COTRTLIC-007", "BR-COTRTLIC-020", "BR-COTRTLIC-026"})
    static TypeListTask readBackward(TypeListTask start, TypeListStore store) {
        TypeListCommarea area = start.programArea().withRows(Collections.nCopies(TypeListCommarea.PAGE_SIZE, TypeListRow.EMPTY));
        area = area.withLastTrCode(area.firstTrCode());
        TypeListMessageArea msgs = start.messages();
        boolean db2Error = start.db2Error();
        int rowNumber = TypeListCommarea.PAGE_SIZE;
        area = area.withNextPageInd(TypeListFlag.YES);
        TypeListOpened opened = store.openBackward(start.edits().filters().criteria(), start.startKey());
        if (!opened.status().isOk()) {
            db2Error = true;
            msgs = msgs.db2IfOff(TypeListLiterals.BACKWARD_OPEN, opened.status());
        }
        TypeListCursor cursor = opened.cursor();
        boolean more = true;
        while (more) {
            TypeListFetched fetched = cursor.fetch();
            if (fetched.status().isOk()) {
                area = area.withRow(rowNumber, fetched.row());
                rowNumber--;
                if (rowNumber == 0) {
                    more = false;
                    area = area.withFirstTrCode(fetched.row().code());
                }
            } else {
                more = false;
                db2Error = true;
                msgs = msgs.db2IfOff(TypeListLiterals.BACKWARD_FETCH, fetched.status());
            }
        }
        TypeListSqlStatus closed = cursor.close();
        if (!closed.isOk()) {
            db2Error = true;
            msgs = msgs.db2IfOff(TypeListLiterals.BACKWARD_CLOSE, closed);
        }
        return finish(start, area, msgs, db2Error);
    }

    private static TypeListTask finish(TypeListTask start, TypeListCommarea area, TypeListMessageArea msgs, boolean db2Error) {
        TypeListTask task = start.withProgramArea(area).withMessages(msgs);
        return db2Error ? task.withDb2Error() : task;
    }
}
