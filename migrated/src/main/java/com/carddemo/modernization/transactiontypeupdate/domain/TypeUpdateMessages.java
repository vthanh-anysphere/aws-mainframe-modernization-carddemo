package com.carddemo.modernization.transactiontypeupdate.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * The literal texts of COTRTUPC, copied byte for byte and padded to the PIC width of the field that holds them:
 * WS-INFO-MSG X(40) (COTRTUPC.cbl:142-165), WS-RETURN-MSG X(75) (COTRTUPC.cbl:167-196), and the program's own
 * identifiers (COTRTUPC.cbl:200-224).
 */
@BusinessRule({"BR-COTRTUPC-043", "BR-COTRTUPC-040", "BR-COTRTUPC-041"})
public final class TypeUpdateMessages {

    public static final int INFO_WIDTH = 40;
    public static final int RETURN_WIDTH = 75;

    /** LIT-THISPGM X(8). */
    public static final String THIS_PROGRAM = "COTRTUPC";
    /** LIT-THISTRANID X(4). */
    public static final String THIS_TRANID = "CTTU";
    /** LIT-THISMAPSET X(8) 'COTRTUP ', moved into 7-byte fields. */
    public static final String THIS_MAPSET = "COTRTUP ";
    /** LIT-THISMAP X(7). */
    public static final String THIS_MAP = "CTRTUPA";
    /** LIT-ADMINPGM X(8). */
    public static final String ADMIN_PROGRAM = "COADM01C";
    /** LIT-ADMINTRANID X(4). */
    public static final String ADMIN_TRANID = "CA00";
    /** LIT-LISTTPGM X(8). */
    public static final String LIST_PROGRAM = "COTRTLIC";

    // WS-INFO-MSG 88-levels.
    /** FOUND-TRANTYPE-DATA: never shown (BR-COTRTUPC-013, BR-COTRTUPC-039). */
    public static final String FOUND_TRANTYPE_DATA = info("Selected transaction type shown above");
    public static final String PROMPT_FOR_SEARCH_KEYS = info("Enter transaction type to be maintained");
    public static final String PROMPT_CREATE_NEW_RECORD = info("Press F05 to add. F12 to cancel");
    public static final String PROMPT_DELETE_CONFIRM = info("Delete this record ? Press F4 to confirm");
    public static final String CONFIRM_DELETE_SUCCESS = info("Delete successful.");
    public static final String PROMPT_FOR_CHANGES = info("Update transaction type details shown.");
    public static final String PROMPT_FOR_NEWDATA = info("Enter new transaction type details.");
    public static final String PROMPT_FOR_CONFIRMATION = info("Changes validated.Press F5 to save");
    public static final String CONFIRM_UPDATE_SUCCESS = info("Changes committed to database");
    public static final String INFORM_FAILURE = info("Changes unsuccessful");

    // WS-RETURN-MSG 88-levels. Those marked never shown are kept because the program tests them (BR-COTRTUPC-039).
    /** WS-EXIT-MESSAGE: never shown. */
    public static final String EXIT_MESSAGE = ret("PF03 pressed.Exiting              ");
    /** WS-INVALID-KEY: never set, but tested at COTRTUPC.cbl:1026. */
    public static final String INVALID_KEY = ret("Invalid Key pressed. ");
    /** WS-NAME-MUST-BE-ALPHA: never shown. */
    public static final String NAME_MUST_BE_ALPHA = ret("Name can only contain alphabets and spaces");
    public static final String RECORD_NOT_FOUND = ret("No record found for this key in database");
    /** NO-SEARCH-CRITERIA-RECEIVED: never shown, the 'must be supplied' text is always set first. */
    public static final String NO_SEARCH_CRITERIA_RECEIVED = ret("No input received");
    public static final String NO_CHANGES_DETECTED = ret("No change detected with respect to values fetched.");
    public static final String COULD_NOT_LOCK_REC_FOR_UPDATE = ret("Could not lock record for update");
    /** DATA-WAS-CHANGED-BEFORE-UPDATE: never set, but tested at COTRTUPC.cbl:1585. */
    public static final String DATA_WAS_CHANGED_BEFORE_UPDATE = ret("Record changed by some one else. Please review");
    public static final String UPDATE_WAS_CANCELLED = ret("Update was cancelled");
    public static final String TABLE_UPDATE_FAILED = ret("Update of record failed");
    public static final String RECORD_DELETE_FAILED = ret("Delete of record failed");
    public static final String DELETE_WAS_CANCELLED = ret("Delete was cancelled");
    public static final String INVALID_KEY_PRESSED = ret("Invalid key pressed");
    /** CODING-TO-BE-DONE: never shown. */
    public static final String CODING_TO_BE_DONE = ret("Looks Good.... so far");

    /** WS-EDIT-VARIABLE-NAME values (COTRTUPC.cbl:758, 826). */
    public static final String TRAN_TYPE_CODE = "Tran Type code";
    public static final String TRANSACTION_DESC = "Transaction Desc";

    // STRING literals of the SQL error messages.
    public static final String READ_ERROR_PREFIX = "Error accessing:";
    public static final String READ_ERROR_TABLE = " TRANSACTION_TYPE table. SQLCODE:";
    public static final String UPDATE_ERROR_PREFIX = "Error updating:";
    public static final String UPDATE_ERROR_TABLE = " TRANSACTION_TYPE Table. SQLCODE:";
    public static final String INSERT_ERROR_PREFIX = "Error inserting record into:";
    public static final String CHILD_RECORDS_PREFIX = "Please delete associated child records first:";
    public static final String DELETE_FAILED_PREFIX = "Delete failed with message:";
    public static final String SQLCODE_LABEL = "SQLCODE :";

    /** WS-RETURN-MSG-OFF VALUE SPACES. */
    public static final String RETURN_MSG_OFF = TypeUpdateText.spaces(RETURN_WIDTH);

    /** ABEND-MSG of the unexpected-state abend (COTRTUPC.cbl:1077). */
    public static final String UNEXPECTED_DATA_SCENARIO = "UNEXPECTED DATA SCENARIO";
    /** Default ABEND-MSG of ABEND-ROUTINE (COTRTUPC.cbl:1678). */
    public static final String UNEXPECTED_ABEND = "UNEXPECTED ABEND OCCURRED.";

    private TypeUpdateMessages() {
    }

    private static String info(String text) {
        return TypeUpdateText.fit(text, INFO_WIDTH);
    }

    private static String ret(String text) {
        return TypeUpdateText.fit(text, RETURN_WIDTH);
    }
}
