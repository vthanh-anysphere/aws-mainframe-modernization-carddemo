package com.example.modernization.records;

/** DRAFT record generated from copybook CSDB2RWY.cpy (source of truth). */
public record Csdb2rwyRecord(
    String wsDispSqlcode,  // WS-DISP-SQLCODE PIC ----9 @0+5
    int wsDummyDb2Int,  // WS-DUMMY-DB2-INT PIC S9(4) @5+3
    String wsDb2ProcessingFlag,  // WS-DB2-PROCESSING-FLAG PIC X(1) @8+1
    String wsDb2CurrentAction,  // WS-DB2-CURRENT-ACTION PIC X(72) @9+72
    short wsDsntiacMesgLen,  // WS-DSNTIAC-MESG-LEN PIC S9(4) @81+2
    String wsDsntiacFmtdTextLine,  // WS-DSNTIAC-FMTD-TEXT-LINE PIC X(72) @83+72
    short wsDsntiacLrecl,  // WS-DSNTIAC-LRECL PIC S9(4) @803+2
    String wsDsntiacErrMsg,  // WS-DSNTIAC-ERR-MSG PIC X(10) @805+10
    String wsDsntiacErrCdX,  // WS-DSNTIAC-ERR-CD-X PIC X(02) @815+2
    int wsDsntiacErrCd  // WS-DSNTIAC-ERR-CD PIC 9(02) @817+2
) {}
