package com.example.modernization.records;

/** DRAFT record generated from copybook CSUSR01Y.cpy (source of truth). */
public record Csusr01yRecord(
    String secUsrId,  // SEC-USR-ID PIC X(08) @0+8
    String secUsrFname,  // SEC-USR-FNAME PIC X(20) @8+20
    String secUsrLname,  // SEC-USR-LNAME PIC X(20) @28+20
    String secUsrPwd,  // SEC-USR-PWD PIC X(08) @48+8
    String secUsrType,  // SEC-USR-TYPE PIC X(01) @56+1
    String secUsrFiller  // SEC-USR-FILLER PIC X(23) @57+23
) {}
