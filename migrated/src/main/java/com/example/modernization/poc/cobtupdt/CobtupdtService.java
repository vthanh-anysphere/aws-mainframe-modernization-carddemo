package com.example.modernization.poc.cobtupdt;

import com.example.modernization.common.BusinessRule;
import com.example.modernization.common.Cobol;
import com.example.modernization.poc.db.Db2SqlCodes;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Savepoint;
import javax.sql.DataSource;
import org.springframework.stereotype.Service;

/**
 * COBTUPDT (app/app-transaction-type-db2/cbl/COBTUPDT.cbl): applies a file of add / update /
 * delete requests to TRANSACTION_TYPE. Same order of operations as the legacy program; the
 * paragraph each method comes from is named in its comment.
 */
@Service
public class CobtupdtService {
    static final int RECORD_LENGTH = 53;
    private static final String ERROR_PREFIX = "Error accessing: TRANSACTION_TYPE table. SQLCODE:";

    private final DataSource dataSource;

    public CobtupdtService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Runs the program; returns the step return code. DISPLAY output goes to {@code sysout}. */
    public int run(Path inpfile, PrintWriter sysout) throws SQLException {
        Run run = new Run(sysout);
        try (Connection con = dataSource.getConnection()) {
            con.setAutoCommit(false);
            run.con = con;
            run.execute(inpfile);
            // DSN RUN commits at normal end of the step (BR-COBTUPDT-011).
            con.commit();
        }
        sysout.flush();
        return run.returnCode;
    }

    private static final class Run {
        private final PrintWriter sysout;
        private Connection con;
        private int returnCode = 0;
        /** WS-RETURN-MSG PIC X(80): never cleared (BR-COBTUPDT-009). */
        private String returnMsg = " ".repeat(80);

        Run(PrintWriter sysout) {
            this.sysout = sysout;
        }

        void display(String line) {
            sysout.print(line);
            sysout.print('\n');
        }

        /** 0001-OPEN-FILES, then 1001-READ-NEXT-RECORDS (fall-through) and 2001-CLOSE-STOP. */
        void execute(Path inpfile) throws SQLException {
            InputStream in = open(inpfile);
            if (in == null) {
                return;
            }
            try (in) {
                byte[] buf = new byte[RECORD_LENGTH];
                while (true) {
                    int n = in.readNBytes(buf, 0, RECORD_LENGTH);
                    if (n <= 0) {
                        break;
                    }
                    String rec = Cobol.pic(new String(buf, 0, n, StandardCharsets.US_ASCII), RECORD_LENGTH);
                    display("PROCESSING   " + rec);
                    treatRecord(rec);
                }
            } catch (IOException e) {
                throw new IllegalStateException("INPFILE read failed", e);
            }
        }

        @BusinessRule("BR-COBTUPDT-012")
        InputStream open(Path inpfile) {
            try {
                InputStream in = Files.newInputStream(inpfile);
                display("OPEN FILE OK");
                return in;
            } catch (IOException e) {
                display("OPEN FILE NOT OK");
                return null;
            }
        }

        /** 1003-TREAT-RECORD. */
        @BusinessRule({"BR-COBTUPDT-001", "BR-COBTUPDT-002"})
        void treatRecord(String rec) throws SQLException {
            String type = rec.substring(0, 1);
            String number = rec.substring(1, 3);
            String desc = rec.substring(3, 53);
            switch (type) {
                case "A" -> {
                    display("ADDING RECORD");
                    insert(number, desc);
                }
                case "U" -> {
                    display("UPDATING RECORD");
                    update(number, desc);
                }
                case "D" -> {
                    display("DELETING RECORD");
                    delete(number);
                }
                case "*" -> display("IGNORING COMMENTED LINE");
                default -> invalidType();
            }
        }

        @BusinessRule("BR-COBTUPDT-003")
        void invalidType() {
            returnMsg = Cobol.stringInto(returnMsg, "ERROR: TYPE NOT VALID");
            abend();
        }

        /** 10031-INSERT-DB. */
        @BusinessRule({"BR-COBTUPDT-004", "BR-COBTUPDT-008", "BR-COBTUPDT-013"})
        void insert(String number, String desc) throws SQLException {
            int sqlcode = execute("INSERT INTO transaction_type (tr_type, tr_description) VALUES (?, ?)", number, desc);
            if (sqlcode == 0) {
                display("RECORD INSERTED SUCCESSFULLY");
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        /** 10032-UPDATE-DB. */
        @BusinessRule({"BR-COBTUPDT-005", "BR-COBTUPDT-007", "BR-COBTUPDT-008"})
        void update(String number, String desc) throws SQLException {
            int sqlcode = execute("UPDATE transaction_type SET tr_description = ? WHERE tr_type = ?", desc, number);
            if (sqlcode == 0) {
                display("RECORD UPDATED SUCCESSFULLY");
            } else if (sqlcode == Db2SqlCodes.NOT_FOUND) {
                notFound();
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        /** 10033-DELETE-DB. */
        @BusinessRule({"BR-COBTUPDT-006", "BR-COBTUPDT-007", "BR-COBTUPDT-008"})
        void delete(String number) throws SQLException {
            int sqlcode = execute("DELETE FROM transaction_type WHERE tr_type = ?", number);
            if (sqlcode == 0) {
                display("RECORD DELETED SUCCESSFULLY");
            } else if (sqlcode == Db2SqlCodes.NOT_FOUND) {
                notFound();
            } else if (sqlcode < 0) {
                sqlError(sqlcode);
            }
        }

        void notFound() {
            returnMsg = Cobol.stringInto(returnMsg, "No records found.");
            abend();
        }

        @BusinessRule({"BR-COBTUPDT-008", "BR-COBTUPDT-009"})
        void sqlError(int sqlcode) {
            returnMsg = Cobol.stringInto(returnMsg, ERROR_PREFIX + Cobol.floatingMinus(sqlcode, 5));
            abend();
        }

        /** 9999-ABEND: displays the message and sets return code 4; processing continues. */
        @BusinessRule({"BR-COBTUPDT-003", "BR-COBTUPDT-010"})
        void abend() {
            display(returnMsg);
            returnCode = 4;
        }

        /**
         * One SQL statement with Db2 statement atomicity: a failing statement is undone alone
         * and the unit of work goes on (BR-COBTUPDT-011). Returns the Db2-style SQLCODE.
         */
        @BusinessRule("BR-COBTUPDT-011")
        int execute(String sql, String... params) throws SQLException {
            Savepoint sp = con.setSavepoint();
            try (PreparedStatement ps = con.prepareStatement(sql)) {
                for (int i = 0; i < params.length; i++) {
                    ps.setString(i + 1, params[i]);
                }
                int rows = ps.executeUpdate();
                con.releaseSavepoint(sp);
                return rows == 0 ? Db2SqlCodes.NOT_FOUND : Db2SqlCodes.OK;
            } catch (SQLException e) {
                con.rollback(sp);
                return Db2SqlCodes.from(e);
            }
        }
    }
}
