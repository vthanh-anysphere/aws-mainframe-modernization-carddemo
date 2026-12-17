package com.example.modernization.records;

/** DRAFT record generated from copybook COMEN02Y.cpy (source of truth). */
public record Comen02yRecord(
    int cdemoMenuOptCount,  // CDEMO-MENU-OPT-COUNT PIC 9(02) @0+2
    int cdemoMenuOptNum,  // CDEMO-MENU-OPT-NUM PIC 9(02) @508+2
    String cdemoMenuOptName,  // CDEMO-MENU-OPT-NAME PIC X(35) @510+35
    String cdemoMenuOptPgmname,  // CDEMO-MENU-OPT-PGMNAME PIC X(08) @545+8
    String cdemoMenuOptUsrtype  // CDEMO-MENU-OPT-USRTYPE PIC X(01) @553+1
) {}
