package com.example.modernization.records;

/** DRAFT record generated from copybook PASFLPCB.CPY (source of truth). */
public record PasflpcbRecord(
    String pasflDbdname,  // PASFL-DBDNAME PIC X(08) @0+8
    String pasflSegLevel,  // PASFL-SEG-LEVEL PIC X(02) @8+2
    String pasflPcbStatus,  // PASFL-PCB-STATUS PIC X(02) @10+2
    String pasflPcbProcopt,  // PASFL-PCB-PROCOPT PIC X(04) @12+4
    String pasflSegName,  // PASFL-SEG-NAME PIC X(08) @20+8
    int pasflKeyfbName,  // PASFL-KEYFB-NAME PIC S9(05) @28+4
    int pasflNumSensegs,  // PASFL-NUM-SENSEGS PIC S9(05) @32+4
    String pasflKeyfb  // PASFL-KEYFB PIC X(100) @36+100
) {}
