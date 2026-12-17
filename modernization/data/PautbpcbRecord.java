package com.example.modernization.records;

/** DRAFT record generated from copybook PAUTBPCB.CPY (source of truth). */
public record PautbpcbRecord(
    String pautDbdname,  // PAUT-DBDNAME PIC X(08) @0+8
    String pautSegLevel,  // PAUT-SEG-LEVEL PIC X(02) @8+2
    String pautPcbStatus,  // PAUT-PCB-STATUS PIC X(02) @10+2
    String pautPcbProcopt,  // PAUT-PCB-PROCOPT PIC X(04) @12+4
    String pautSegName,  // PAUT-SEG-NAME PIC X(08) @20+8
    int pautKeyfbName,  // PAUT-KEYFB-NAME PIC S9(05) @28+4
    int pautNumSensegs,  // PAUT-NUM-SENSEGS PIC S9(05) @32+4
    String pautKeyfb  // PAUT-KEYFB PIC X(255) @36+255
) {}
