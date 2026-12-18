package com.carddemo.modernization.transactiontypelist.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;

/**
 * WS-CONSTANTS and the message literals of COTRTLIC, copied byte for byte (COTRTLIC.cbl:42-72, 235-262 and the
 * inline literals at the lines cited). Information texts are PIC X(45) (WS-INFO-MSG), error texts PIC X(75)
 * (WS-RETURN-MSG); callers pad them with {@link TypeListText#pad}.
 */
@BusinessRule({"BR-COTRTLIC-031", "BR-COTRTLIC-034"})
public final class TypeListLiterals {

    /** LIT-THISPGM. */
    public static final String THIS_PROGRAM = "COTRTLIC";
    /** LIT-THISTRANID. */
    public static final String THIS_TRANID = "CTLI";
    /** LIT-THISMAPSET PIC X(7). */
    public static final String THIS_MAPSET = "COTRTLI";
    /** LIT-THISMAP PIC X(7). */
    public static final String THIS_MAP = "CTRTLIA";
    /** LIT-ADMINPGM. */
    public static final String ADMIN_PROGRAM = "COADM01C";
    /** LIT-ADMINTRANID. */
    public static final String ADMIN_TRANID = "CA00";
    /** LIT-ADMINMAPSET: declared, never used (line 49). */
    public static final String ADMIN_MAPSET = "COADM01";
    /** LIT-ADDTPGM. */
    public static final String ADD_PROGRAM = "COTRTUPC";
    /** LIT-ADDTTRANID. */
    public static final String ADD_TRANID = "CTTU";
    /** LIT-ADDTMAPSET. */
    public static final String ADD_MAPSET = "COTRTUP";
    /** LIT-ADDTMAP. */
    public static final String ADD_MAP = "CTRTUPA";
    /** LIT-ASTERISK PIC X(7) VALUE '*'. */
    public static final String ASTERISK = "*      ";

    /** 88 WS-INFORM-REC-ACTIONS. */
    public static final String INFORM_REC_ACTIONS = "Type U to update, D to delete any record";
    /** 88 WS-INFORM-DELETE. */
    public static final String INFORM_DELETE = "Delete HIGHLIGHTED row ? Press F10 to confirm";
    /** 88 WS-INFORM-UPDATE. */
    public static final String INFORM_UPDATE = "Update HIGHLIGHTED row. Press F10 to save";
    /** 88 WS-INFORM-DELETE-SUCCESS (no space after the period, as in the source). */
    public static final String INFORM_DELETE_SUCCESS = "HIGHLIGHTED row deleted.Hit Enter to continue";
    /** 88 WS-INFORM-UPDATE-SUCCESS. */
    public static final String INFORM_UPDATE_SUCCESS = "HIGHLIGHTED row was updated";

    /** 88 WS-EXIT-MESSAGE: set on PF2 (line 642), never shown. */
    public static final String EXIT_MESSAGE = "PF03 pressed. Exiting";
    /** 88 WS-MESG-NO-RECORDS-FOUND. */
    public static final String NO_RECORDS_FOUND = "No records found for this search condition.";
    /** 88 WS-MESG-NO-MORE-RECORDS. */
    public static final String NO_MORE_RECORDS = "No more pages for these search conditions";
    /** 88 WS-MESG-MORE-THAN-1-ACTION. */
    public static final String MORE_THAN_1_ACTION = "Please select only 1 action";
    /** 88 WS-MESG-INVALID-ACTION-CODE. */
    public static final String INVALID_ACTION_CODE = "Action code selected is invalid";
    /** 88 WS-MESG-NO-CHANGES-DETECTED. */
    public static final String NO_CHANGES_DETECTED = "No change detected with respect to database values.";
    /** Line 1116. */
    public static final String TYPE_FILTER_NOT_NUMERIC = "TYPE CODE FILTER,IF SUPPLIED MUST BE A 2 DIGIT NUMBER";
    /** Line 1264. */
    public static final String NO_RECORDS_FOR_FILTERS = "No Records found for these filter conditions";
    /** Line 1534. */
    public static final String NO_PREVIOUS_PAGES = "No previous pages to display";
    /** Line 1539. */
    public static final String NO_MORE_PAGES = "No more pages to display";
    /** Line 1198. */
    public static final String MUST_BE_SUPPLIED = " must be supplied.";
    /** Line 1225. */
    public static final String ALPHANUMERIC_ONLY = " can have numbers or alphabets only.";
    /** MOVE 'Transaction Desc' TO WS-EDIT-VARIABLE-NAME (line 1083). */
    public static final String DESCRIPTION_FIELD_NAME = "Transaction Desc";

    /** WS-DB2-CURRENT-ACTION texts (CSDB2RPY.cpy:24 and COTRTLIC.cbl:1686, 1712, 1784, 1830, 1868, 1878, 1887, 1923, 1933, 1962, 1990, 2017, 2046). */
    public static final String DB2_ACCESS_FAILURE = "Db2 access failure. ";
    public static final String FORWARD_FETCH = "C-TR-TYPE-FORWARD fetch";
    public static final String FORWARD_CLOSE = "C-TR-TYPE-FORWARD close";
    public static final String FORWARD_OPEN = "C-TR-TYPE-FORWARD Open";
    public static final String BACKWARD_FETCH = "Error on fetch Cursor C-TR-TYPE-BACKWARD";
    public static final String BACKWARD_OPEN = "C-TR-TYPE-BACKWARD Open";
    public static final String BACKWARD_CLOSE = "C-TR-TYPE-BACKWARD close";
    public static final String COUNT_FAILED = "Error reading TRANSACTION_TYPE table ";
    public static final String UPDATE_NOT_FOUND = "Record not found. Deleted by others ? ";
    public static final String UPDATE_DEADLOCK = "Deadlock. Someone else updating ?";
    public static final String UPDATE_FAILED = "Update failed with";
    public static final String DELETE_CHILD_ROWS = "Please delete associated child records first:";
    public static final String DELETE_FAILED = "Delete failed with message:";

    private TypeListLiterals() {
    }
}
