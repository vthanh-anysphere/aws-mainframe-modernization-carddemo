package com.example.modernization.records;

/** DRAFT record generated from copybook CVTRA07Y.cpy (source of truth). */
public record Cvtra07yRecord(
    String reptShortName,  // REPT-SHORT-NAME PIC X(38) @0+38
    String reptLongName,  // REPT-LONG-NAME PIC X(41) @38+41
    String reptDateHeader,  // REPT-DATE-HEADER PIC X(12) @79+12
    String reptStartDate,  // REPT-START-DATE PIC X(10) @91+10
    String reptEndDate,  // REPT-END-DATE PIC X(10) @105+10
    String tranReportTransId,  // TRAN-REPORT-TRANS-ID PIC X(16) @115+16
    String tranReportAccountId,  // TRAN-REPORT-ACCOUNT-ID PIC X(11) @132+11
    String tranReportTypeCd,  // TRAN-REPORT-TYPE-CD PIC X(02) @144+2
    String tranReportTypeDesc,  // TRAN-REPORT-TYPE-DESC PIC X(15) @147+15
    int tranReportCatCd,  // TRAN-REPORT-CAT-CD PIC 9(04) @163+4
    String tranReportCatDesc,  // TRAN-REPORT-CAT-DESC PIC X(29) @168+29
    String tranReportSource,  // TRAN-REPORT-SOURCE PIC X(10) @198+10
    String tranReportAmt,  // TRAN-REPORT-AMT PIC -ZZZ,ZZZ,ZZZ.ZZ @212+15
    String transactionHeader2,  // TRANSACTION-HEADER-2 PIC X(133) @343+133
    String reptPageTotal,  // REPT-PAGE-TOTAL PIC +ZZZ,ZZZ,ZZZ.ZZ @573+15
    String reptAccountTotal,  // REPT-ACCOUNT-TOTAL PIC +ZZZ,ZZZ,ZZZ.ZZ @685+15
    String reptGrandTotal  // REPT-GRAND-TOTAL PIC +ZZZ,ZZZ,ZZZ.ZZ @797+15
) {}
