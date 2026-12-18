package com.example.modernization.records;

/** DRAFT record generated from copybook COCOM01Y.cpy (source of truth). */
public record Cocom01yRecord(
    String cdemoFromTranid,  // CDEMO-FROM-TRANID PIC X(04) @0+4
    String cdemoFromProgram,  // CDEMO-FROM-PROGRAM PIC X(08) @4+8
    String cdemoToTranid,  // CDEMO-TO-TRANID PIC X(04) @12+4
    String cdemoToProgram,  // CDEMO-TO-PROGRAM PIC X(08) @16+8
    String cdemoUserId,  // CDEMO-USER-ID PIC X(08) @24+8
    String cdemoUserType,  // CDEMO-USER-TYPE PIC X(01) @32+1
    int cdemoPgmContext,  // CDEMO-PGM-CONTEXT PIC 9(01) @33+1
    int cdemoCustId,  // CDEMO-CUST-ID PIC 9(09) @34+9
    String cdemoCustFname,  // CDEMO-CUST-FNAME PIC X(25) @43+25
    String cdemoCustMname,  // CDEMO-CUST-MNAME PIC X(25) @68+25
    String cdemoCustLname,  // CDEMO-CUST-LNAME PIC X(25) @93+25
    long cdemoAcctId,  // CDEMO-ACCT-ID PIC 9(11) @118+11
    String cdemoAcctStatus,  // CDEMO-ACCT-STATUS PIC X(01) @129+1
    long cdemoCardNum,  // CDEMO-CARD-NUM PIC 9(16) @130+16
    String cdemoLastMap,  // CDEMO-LAST-MAP PIC X(7) @146+7
    String cdemoLastMapset  // CDEMO-LAST-MAPSET PIC X(7) @153+7
) {}
