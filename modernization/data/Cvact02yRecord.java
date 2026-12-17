package com.example.modernization.records;

/** DRAFT record generated from copybook CVACT02Y.cpy (source of truth). */
public record Cvact02yRecord(
    String cardNum,  // CARD-NUM PIC X(16) @0+16
    long cardAcctId,  // CARD-ACCT-ID PIC 9(11) @16+11
    int cardCvvCd,  // CARD-CVV-CD PIC 9(03) @27+3
    String cardEmbossedName,  // CARD-EMBOSSED-NAME PIC X(50) @30+50
    String cardExpiraionDate,  // CARD-EXPIRAION-DATE PIC X(10) @80+10
    String cardActiveStatus  // CARD-ACTIVE-STATUS PIC X(01) @90+1
) {}
