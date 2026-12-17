package com.example.modernization.poc.cobtupdt;

import com.example.modernization.poc.common.SqlCode;
import com.example.modernization.shared.BusinessRule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * COBTUPDT (app/app-transaction-type-db2/cbl/COBTUPDT.cbl): applies INPFILE add/update/delete
 * requests to the transaction-type table in file order and returns the DISPLAY lines (SYSTSPRT)
 * with the program's return code. The caller owns the single unit of work (DSN RUN commits once
 * at normal end).
 */
@Service
public class Cobtupdt {

    static final String OPEN_FILE_OK = "OPEN FILE OK";
    static final String OPEN_FILE_NOT_OK = "OPEN FILE NOT OK";
    static final String PROCESSING = "PROCESSING   ";
    static final String ADDING = "ADDING RECORD";
    static final String UPDATING = "UPDATING RECORD";
    static final String DELETING = "DELETING RECORD";
    static final String IGNORING = "IGNORING COMMENTED LINE";
    static final String INSERTED = "RECORD INSERTED SUCCESSFULLY";
    static final String UPDATED = "RECORD UPDATED SUCCESSFULLY";
    static final String DELETED = "RECORD DELETED SUCCESSFULLY";
    static final String TYPE_NOT_VALID = "ERROR: TYPE NOT VALID";
    static final String NO_RECORDS = "No records found.";
    static final String ERROR_ACCESSING = "Error accessing:";
    static final String TABLE_SQLCODE = " TRANSACTION_TYPE table. SQLCODE:";
    static final int RETURN_MSG_LENGTH = 80;
    static final int ERROR_RETURN_CODE = 4;

    public record RunResult(List<String> displayLines, int returnCode) {}

    private final TransactionTypeMaintenance table;

    public Cobtupdt(TransactionTypeMaintenance table) {
        this.table = table;
    }

    /** 0001-OPEN-FILES (status 00) through 2001-CLOSE-STOP: one pass over the opened INPFILE. */
    @BusinessRule("BR-COBTUPDT-001")
    @BusinessRule("BR-COBTUPDT-008")
    @BusinessRule("BR-COBTUPDT-012")
    @BusinessRule("BR-COBTUPDT-014")
    public RunResult run(Iterable<String> inpfileLines) {
        Run run = new Run();
        run.display(OPEN_FILE_OK);
        for (String line : inpfileLines) {
            InputRecord rec = InputRecord.fromLine(line);
            run.display(PROCESSING + rec.raw());
            run.treatRecord(rec);
        }
        return new RunResult(List.copyOf(run.lines), run.returnCode);
    }

    /** WS-VAR-SQLCODE PIC ----9: floating minus, four digit positions, high-order digits lost. */
    @BusinessRule("BR-COBTUPDT-007")
    static String editSqlcode(int sqlcode) {
        String digits = Integer.toString(Math.abs(sqlcode) % 10000);
        String edited = sqlcode < 0 ? "-" + digits : digits;
        return " ".repeat(5 - edited.length()) + edited;
    }

    /** Working storage of one execution (WS-RETURN-MSG starts as spaces and is never cleared). */
    private final class Run {
        private final List<String> lines = new ArrayList<>();
        private final char[] returnMsg = blank(RETURN_MSG_LENGTH);
        private int returnCode;

        void display(String text) {
            lines.add(text);
        }

        /** 1003-TREAT-RECORD. */
        @BusinessRule("BR-COBTUPDT-001")
        @BusinessRule("BR-COBTUPDT-002")
        void treatRecord(InputRecord rec) {
            switch (rec.type()) {
                case 'A' -> {
                    display(ADDING);
                    insertDb(rec);
                }
                case 'U' -> {
                    display(UPDATING);
                    updateDb(rec);
                }
                case 'D' -> {
                    display(DELETING);
                    deleteDb(rec);
                }
                case '*' -> display(IGNORING);
                default -> {
                    stringIntoReturnMsg(TYPE_NOT_VALID);
                    abend();
                }
            }
        }

        /** 10031-INSERT-DB: positive SQLCODEs fall through the EVALUATE silently. */
        @BusinessRule("BR-COBTUPDT-003")
        @BusinessRule("BR-COBTUPDT-007")
        @BusinessRule("BR-COBTUPDT-010")
        void insertDb(InputRecord rec) {
            int sqlcode = table.insert(rec.number(), rec.description());
            if (sqlcode == SqlCode.OK) {
                display(INSERTED);
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        /** 10032-UPDATE-DB. */
        @BusinessRule("BR-COBTUPDT-004")
        @BusinessRule("BR-COBTUPDT-006")
        @BusinessRule("BR-COBTUPDT-007")
        @BusinessRule("BR-COBTUPDT-010")
        void updateDb(InputRecord rec) {
            int sqlcode = table.update(rec.number(), rec.description());
            if (sqlcode == SqlCode.OK) {
                display(UPDATED);
            } else if (sqlcode == SqlCode.NOT_FOUND) {
                stringIntoReturnMsg(NO_RECORDS);
                abend();
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        /** 10033-DELETE-DB: the description is not used. */
        @BusinessRule("BR-COBTUPDT-005")
        @BusinessRule("BR-COBTUPDT-006")
        @BusinessRule("BR-COBTUPDT-007")
        @BusinessRule("BR-COBTUPDT-010")
        void deleteDb(InputRecord rec) {
            int sqlcode = table.delete(rec.number());
            if (sqlcode == SqlCode.OK) {
                display(DELETED);
            } else if (sqlcode == SqlCode.NOT_FOUND) {
                stringIntoReturnMsg(NO_RECORDS);
                abend();
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        @BusinessRule("BR-COBTUPDT-007")
        void sqlError(int sqlcode) {
            stringIntoReturnMsg(ERROR_ACCESSING, TABLE_SQLCODE, editSqlcode(sqlcode));
            abend();
        }

        /** STRING ... DELIMITED BY SIZE INTO WS-RETURN-MSG: overlays from position 1, the rest is kept. */
        @BusinessRule("BR-COBTUPDT-011")
        void stringIntoReturnMsg(String... parts) {
            String text = String.join("", parts);
            int n = Math.min(text.length(), RETURN_MSG_LENGTH);
            text.getChars(0, n, returnMsg, 0);
        }

        /** 9999-ABEND: displays the 80-byte message, sets RC 4 and returns; nothing stops or rolls back. */
        @BusinessRule("BR-COBTUPDT-008")
        @BusinessRule("BR-COBTUPDT-016")
        void abend() {
            display(new String(returnMsg));
            returnCode = ERROR_RETURN_CODE;
        }
    }

    private static char[] blank(int n) {
        char[] c = new char[n];
        Arrays.fill(c, ' ');
        return c;
    }
}
