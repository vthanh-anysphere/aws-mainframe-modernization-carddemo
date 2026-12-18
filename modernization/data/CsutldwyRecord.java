package com.example.modernization.records;

/** DRAFT record generated from copybook CSUTLDWY.cpy (source of truth). */
public record CsutldwyRecord(
    String wsEditDateCc,  // WS-EDIT-DATE-CC PIC X(2) @0+2
    int wsEditDateCcN,  // WS-EDIT-DATE-CC-N PIC 9(2) @2+2
    String wsEditDateYy,  // WS-EDIT-DATE-YY PIC X(2) @2+2
    int wsEditDateYyN,  // WS-EDIT-DATE-YY-N PIC 9(2) @4+2
    int wsEditDateCcyyN,  // WS-EDIT-DATE-CCYY-N PIC 9(4) @4+4
    String wsEditDateMm,  // WS-EDIT-DATE-MM PIC X(2) @4+2
    int wsEditDateMmN,  // WS-EDIT-DATE-MM-N PIC 9(2) @6+2
    String wsEditDateDd,  // WS-EDIT-DATE-DD PIC X(2) @6+2
    int wsEditDateDdN,  // WS-EDIT-DATE-DD-N PIC 9(2) @8+2
    int wsEditDateCcyymmddN,  // WS-EDIT-DATE-CCYYMMDD-N PIC 9(8) @8+8
    int wsEditDateBinary,  // WS-EDIT-DATE-BINARY PIC S9(9) @8+4
    String wsCurrentDateYyyymmdd,  // WS-CURRENT-DATE-YYYYMMDD PIC X(8) @12+8
    int wsCurrentDateYyyymmddN,  // WS-CURRENT-DATE-YYYYMMDD-N PIC 9(8) @20+8
    int wsCurrentDateBinary,  // WS-CURRENT-DATE-BINARY PIC S9(9) @20+4
    String wsEditYearFlg,  // WS-EDIT-YEAR-FLG PIC X(01) @24+1
    String wsEditMonth,  // WS-EDIT-MONTH PIC X(01) @25+1
    String wsEditDay,  // WS-EDIT-DAY PIC X(01) @26+1
    String wsDateFormat,  // WS-DATE-FORMAT PIC X(08) @27+8
    String wsSeverity,  // WS-SEVERITY PIC X(04) @35+4
    int wsSeverityN,  // WS-SEVERITY-N PIC 9(4) @39+4
    String wsMsgNo,  // WS-MSG-NO PIC X(04) @50+4
    int wsMsgNoN,  // WS-MSG-NO-N PIC 9(4) @54+4
    String wsResult,  // WS-RESULT PIC X(15) @55+15
    String wsDate,  // WS-DATE PIC X(10) @80+10
    String wsDateFmt  // WS-DATE-FMT PIC X(10) @101+10
) {}
