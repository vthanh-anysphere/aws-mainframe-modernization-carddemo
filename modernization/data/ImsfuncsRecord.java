package com.example.modernization.records;

/** DRAFT record generated from copybook IMSFUNCS.cpy (source of truth). */
public record ImsfuncsRecord(
    String funcGu,  // FUNC-GU PIC X(04) @0+4
    String funcGhu,  // FUNC-GHU PIC X(04) @4+4
    String funcGn,  // FUNC-GN PIC X(04) @8+4
    String funcGhn,  // FUNC-GHN PIC X(04) @12+4
    String funcGnp,  // FUNC-GNP PIC X(04) @16+4
    String funcGhnp,  // FUNC-GHNP PIC X(04) @20+4
    String funcRepl,  // FUNC-REPL PIC X(04) @24+4
    String funcIsrt,  // FUNC-ISRT PIC X(04) @28+4
    String funcDlet,  // FUNC-DLET PIC X(04) @32+4
    int parmcount  // PARMCOUNT PIC S9(05) @36+4
) {}
