package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.EditedPicture;
import java.math.BigDecimal;

/**
 * The SQLCA after one statement, as far as COTRTUPC reads it: SQLCODE and SQLERRM (SQLERRML S9(4) COMP, a 2-byte
 * binary length, then SQLERRMC X(70)). A failure whose SQLSTATE the legacy source does not name has no SQLCODE
 * (MIGRATION_NOTES OQ-6-1): {@link #unmappedSqlstate()} carries the SQLSTATE and {@link #sqlcode()} must not be
 * read.
 */
@BusinessRule("BR-COTRTUPC-044")
public record TypeUpdateSqlResult(int sqlcode, String unmappedSqlstate, String errorText) {

    /** WS-DISP-SQLCODE PIC ----9 (COTRTUPC.cbl:68). */
    private static final EditedPicture DISP_SQLCODE = EditedPicture.of("----9");
    private static final int ERRMC_WIDTH = 70;

    public static final int SUCCESS = 0;
    /** Row not found (COTRTUPC.cbl:1489, 1558). */
    public static final int NOT_FOUND = 100;
    /** Deadlock or timeout on the update (COTRTUPC.cbl:1561). */
    public static final int LOCK_FAILED = -911;
    /** Delete restricted by a dependent row (COTRTUPC.cbl:1638). */
    public static final int CHILD_ROWS_EXIST = -532;

    public static TypeUpdateSqlResult ok() {
        return new TypeUpdateSqlResult(SUCCESS, "", "");
    }

    public static TypeUpdateSqlResult notFound() {
        return new TypeUpdateSqlResult(NOT_FOUND, "", "");
    }

    public static TypeUpdateSqlResult failed(int sqlcode, String errorText) {
        return new TypeUpdateSqlResult(sqlcode, "", errorText);
    }

    public static TypeUpdateSqlResult unmapped(String sqlstate, String errorText) {
        return new TypeUpdateSqlResult(0, sqlstate, errorText);
    }

    public boolean isUnmapped() {
        return !unmappedSqlstate.isEmpty();
    }

    /** SQLCODE, for a statement whose outcome has one; otherwise the failure cannot be shown without inventing a code. */
    public int code() {
        if (isUnmapped()) {
            throw new IllegalStateException("SQLSTATE " + unmappedSqlstate + " has no Db2 SQLCODE named in COTRTUPC (OQ-6-1)");
        }
        return sqlcode;
    }

    /** SQLERRM: the binary length of SQLERRMC (high byte, low byte) and SQLERRMC padded to 70 characters. */
    public String sqlerrm() {
        String mc = TypeUpdateText.fit(errorText, ERRMC_WIDTH);
        int length = Math.min(errorText.length(), ERRMC_WIDTH);
        return String.valueOf((char) (length >> 8)) + (char) (length & 0xFF) + mc;
    }

    /** MOVE SQLCODE TO WS-DISP-SQLCODE. */
    public static String display(int sqlcode) {
        return DISP_SQLCODE.format(BigDecimal.valueOf(sqlcode));
    }
}
