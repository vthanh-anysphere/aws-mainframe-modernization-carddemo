package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BinaryNumber;
import com.example.carddemo.platform.cobol.EditedPicture;
import com.example.carddemo.platform.cobol.PicNumber;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * What a statement leaves in the SQLCA for this program: SQLCODE and the SQLERRM group, which the program appends
 * to its messages as a whole (COTRTUPC.cbl:1504, 1574, 1614, 1645-1646, 1658). The group is a binary length,
 * SQLERRML S9(4) COMP, followed by the text, SQLERRMC X(70) (rule BR-COTRTUPC-020); held as one character per byte.
 */
public record SqlResult(int sqlcode, String sqlerrm) {

    /** Db2 "row not found", tested at COTRTUPC.cbl:1489 and 1558. */
    public static final int NOT_FOUND = 100;
    /** Db2 deadlock or timeout, tested at COTRTUPC.cbl:1561 (and COTRTLIC.cbl:1870). */
    public static final int LOCK_FAILURE = -911;
    /** Db2 delete blocked by a RESTRICT foreign key, tested at COTRTUPC.cbl:1638. */
    public static final int DELETE_RESTRICTED = -532;

    public static final int SQLERRM_LENGTH = 72;
    private static final int SQLERRMC_LENGTH = 70;
    private static final PicNumber SQLERRML = PicNumber.of("S9(4)");
    /** WS-DISP-SQLCODE PIC ----9 (COTRTUPC.cbl:68). */
    private static final EditedPicture DISP_SQLCODE = EditedPicture.of("----9");

    public SqlResult {
        if (sqlerrm.length() != SQLERRM_LENGTH) {
            throw new IllegalArgumentException("SQLERRM is S9(4) COMP + X(70)");
        }
    }

    /** A statement outcome with its message tokens; the length half of SQLERRM is the token length. */
    public static SqlResult of(int sqlcode, String messageText) {
        String text = Alphanumeric.move(messageText, SQLERRMC_LENGTH);
        int length = Math.min(messageText.length(), SQLERRMC_LENGTH);
        byte[] binary = BinaryNumber.encode(BigDecimal.valueOf(length), SQLERRML);
        return new SqlResult(sqlcode, new String(binary, StandardCharsets.ISO_8859_1) + text);
    }

    public static SqlResult success() {
        return of(0, "");
    }

    public static SqlResult notFound() {
        return of(NOT_FOUND, "");
    }

    public boolean isSuccess() {
        return sqlcode == 0;
    }

    public boolean isNotFound() {
        return sqlcode == NOT_FOUND;
    }

    public boolean isError() {
        return sqlcode < 0;
    }

    /** MOVE SQLCODE TO WS-DISP-SQLCODE. */
    public String displayed() {
        return DISP_SQLCODE.format(BigDecimal.valueOf(sqlcode));
    }
}
