package com.example.modernization.records;

/** DRAFT record generated from copybook CSDAT01Y.cpy (source of truth). */
public record Csdat01yRecord(
    int wsCurdateYear,  // WS-CURDATE-YEAR PIC 9(04) @0+4
    int wsCurdateMonth,  // WS-CURDATE-MONTH PIC 9(02) @4+2
    int wsCurdateDay,  // WS-CURDATE-DAY PIC 9(02) @6+2
    int wsCurdateN,  // WS-CURDATE-N PIC 9(08) @8+8
    int wsCurtimeHours,  // WS-CURTIME-HOURS PIC 9(02) @8+2
    int wsCurtimeMinute,  // WS-CURTIME-MINUTE PIC 9(02) @10+2
    int wsCurtimeSecond,  // WS-CURTIME-SECOND PIC 9(02) @12+2
    int wsCurtimeMilsec,  // WS-CURTIME-MILSEC PIC 9(02) @14+2
    int wsCurtimeN,  // WS-CURTIME-N PIC 9(08) @16+8
    int wsCurdateMm,  // WS-CURDATE-MM PIC 9(02) @16+2
    int wsCurdateDd,  // WS-CURDATE-DD PIC 9(02) @19+2
    int wsCurdateYy,  // WS-CURDATE-YY PIC 9(02) @22+2
    int wsCurtimeHh,  // WS-CURTIME-HH PIC 9(02) @24+2
    int wsCurtimeMm,  // WS-CURTIME-MM PIC 9(02) @27+2
    int wsCurtimeSs,  // WS-CURTIME-SS PIC 9(02) @30+2
    int wsTimestampDtYyyy,  // WS-TIMESTAMP-DT-YYYY PIC 9(04) @32+4
    int wsTimestampDtMm,  // WS-TIMESTAMP-DT-MM PIC 9(02) @37+2
    int wsTimestampDtDd,  // WS-TIMESTAMP-DT-DD PIC 9(02) @40+2
    int wsTimestampTmHh,  // WS-TIMESTAMP-TM-HH PIC 9(02) @43+2
    int wsTimestampTmMm,  // WS-TIMESTAMP-TM-MM PIC 9(02) @46+2
    int wsTimestampTmSs,  // WS-TIMESTAMP-TM-SS PIC 9(02) @49+2
    int wsTimestampTmMs6  // WS-TIMESTAMP-TM-MS6 PIC 9(06) @52+6
) {}
