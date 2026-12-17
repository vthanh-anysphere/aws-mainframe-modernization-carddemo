package com.example.modernization.records;

/** DRAFT record generated from copybook CVACT03Y.cpy (source of truth). */
public record Cvact03yRecord(
    String xrefCardNum,  // XREF-CARD-NUM PIC X(16) @0+16
    int xrefCustId,  // XREF-CUST-ID PIC 9(09) @16+9
    long xrefAcctId  // XREF-ACCT-ID PIC 9(11) @25+11
) {}
