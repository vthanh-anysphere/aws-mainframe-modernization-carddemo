package com.carddemo.modernization.transactiontype.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.EditedPicture;
import java.math.BigDecimal;

/** The literal DISPLAY and STRING texts of COBTUPDT, in one place. */
public final class MaintenanceMessages {

    public static final String OPEN_OK = "OPEN FILE OK";
    public static final String OPEN_NOT_OK = "OPEN FILE NOT OK";
    public static final String PROCESSING = "PROCESSING   ";
    public static final String ADDING = "ADDING RECORD";
    public static final String UPDATING = "UPDATING RECORD";
    public static final String DELETING = "DELETING RECORD";
    public static final String IGNORING = "IGNORING COMMENTED LINE";
    public static final String INSERTED = "RECORD INSERTED SUCCESSFULLY";
    public static final String UPDATED = "RECORD UPDATED SUCCESSFULLY";
    public static final String DELETED = "RECORD DELETED SUCCESSFULLY";
    public static final String TYPE_NOT_VALID = "ERROR: TYPE NOT VALID";
    public static final String NO_RECORDS = "No records found.";

    /** WS-VAR-SQLCODE PIC ----9. (COBTUPDT.cbl:65). */
    private static final EditedPicture SQLCODE = EditedPicture.of("----9");

    private MaintenanceMessages() {
    }

    /** COBTUPDT.cbl:155-161 and its two copies: the SQLCODE edited to five characters. */
    @BusinessRule("BR-COBTUPDT-010")
    public static String tableError(SqlOutcome outcome) {
        return "Error accessing:" + " TRANSACTION_TYPE table. SQLCODE:" + SQLCODE.format(BigDecimal.valueOf(outcome.sqlcode()));
    }
}
