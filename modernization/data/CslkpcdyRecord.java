package com.example.modernization.records;

/** DRAFT record generated from copybook CSLKPCDY.cpy (source of truth). */
public record CslkpcdyRecord(
    String wsUsPhoneAreaCodeToEdit,  // WS-US-PHONE-AREA-CODE-TO-EDIT PIC XXX @0+3
    String usStateCodeToEdit,  // US-STATE-CODE-TO-EDIT PIC X(2) @3+2
    String usStateAndFirstZip2,  // US-STATE-AND-FIRST-ZIP2 PIC X(4) @5+4
    String last3OfZip  // LAST-3-OF-ZIP PIC X(3) @9+3
) {}
