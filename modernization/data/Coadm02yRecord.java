package com.example.modernization.records;

/** DRAFT record generated from copybook COADM02Y.cpy (source of truth). */
public record Coadm02yRecord(
    int cdemoAdminOptCount,  // CDEMO-ADMIN-OPT-COUNT PIC 9(02) @0+2
    int cdemoAdminOptNum,  // CDEMO-ADMIN-OPT-NUM PIC 9(02) @272+2
    String cdemoAdminOptName,  // CDEMO-ADMIN-OPT-NAME PIC X(35) @274+35
    String cdemoAdminOptPgmname  // CDEMO-ADMIN-OPT-PGMNAME PIC X(08) @309+8
) {}
