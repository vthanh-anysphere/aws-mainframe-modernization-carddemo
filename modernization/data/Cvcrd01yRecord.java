package com.example.modernization.records;

/** DRAFT record generated from copybook CVCRD01Y.cpy (source of truth). */
public record Cvcrd01yRecord(
    String ccardAid,  // CCARD-AID PIC X(5) @0+5
    String ccardNextProg,  // CCARD-NEXT-PROG PIC X(8) @5+8
    String ccardNextMapset,  // CCARD-NEXT-MAPSET PIC X(7) @13+7
    String ccardNextMap,  // CCARD-NEXT-MAP PIC X(7) @20+7
    String ccardErrorMsg,  // CCARD-ERROR-MSG PIC X(75) @27+75
    String ccardReturnMsg,  // CCARD-RETURN-MSG PIC X(75) @102+75
    String ccAcctId,  // CC-ACCT-ID PIC X(11) @177+11
    long ccAcctIdN,  // CC-ACCT-ID-N PIC 9(11) @188+11
    String ccCardNum,  // CC-CARD-NUM PIC X(16) @188+16
    long ccCardNumN,  // CC-CARD-NUM-N PIC 9(16) @204+16
    String ccCustId,  // CC-CUST-ID PIC X(09) @204+9
    int ccCustIdN  // CC-CUST-ID-N PIC 9(9) @213+9
) {}
