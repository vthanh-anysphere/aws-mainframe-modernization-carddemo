package com.example.modernization.records;

/** DRAFT record generated from copybook PADFLPCB.CPY (source of truth). */
public record PadflpcbRecord(
    String padflDbdname,  // PADFL-DBDNAME PIC X(08) @0+8
    String padflSegLevel,  // PADFL-SEG-LEVEL PIC X(02) @8+2
    String padflPcbStatus,  // PADFL-PCB-STATUS PIC X(02) @10+2
    String padflPcbProcopt,  // PADFL-PCB-PROCOPT PIC X(04) @12+4
    String padflSegName,  // PADFL-SEG-NAME PIC X(08) @20+8
    int padflKeyfbName,  // PADFL-KEYFB-NAME PIC S9(05) @28+4
    int padflNumSensegs,  // PADFL-NUM-SENSEGS PIC S9(05) @32+4
    String padflKeyfb  // PADFL-KEYFB PIC X(255) @36+255
) {}
