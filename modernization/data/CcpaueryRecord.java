package com.example.modernization.records;

/** DRAFT record generated from copybook CCPAUERY.cpy (source of truth). */
public record CcpaueryRecord(
    String errDate,  // ERR-DATE PIC X(06) @0+6
    String errTime,  // ERR-TIME PIC X(06) @6+6
    String errApplication,  // ERR-APPLICATION PIC X(08) @12+8
    String errProgram,  // ERR-PROGRAM PIC X(08) @20+8
    String errLocation,  // ERR-LOCATION PIC X(04) @28+4
    String errLevel,  // ERR-LEVEL PIC X(01) @32+1
    String errSubsystem,  // ERR-SUBSYSTEM PIC X(01) @33+1
    String errCode1,  // ERR-CODE-1 PIC X(09) @34+9
    String errCode2,  // ERR-CODE-2 PIC X(09) @43+9
    String errMessage,  // ERR-MESSAGE PIC X(50) @52+50
    String errEventKey  // ERR-EVENT-KEY PIC X(20) @102+20
) {}
