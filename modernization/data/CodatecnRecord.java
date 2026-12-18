package com.example.modernization.records;

/** DRAFT record generated from copybook CODATECN.cpy (source of truth). */
public record CodatecnRecord(
    String codatecnType,  // CODATECN-TYPE PIC X @0+1
    String codatecnInpDate,  // CODATECN-INP-DATE PIC X(20) @1+20
    String codatecn1yyyy,  // CODATECN-1YYYY PIC XXXX @21+4
    String codatecn1mm,  // CODATECN-1MM PIC XX @25+2
    String codatecn1dd,  // CODATECN-1DD PIC XX @27+2
    String codatecn1fil,  // CODATECN-1FIL PIC X(12) @29+12
    String codatecn1oYyyy,  // CODATECN-1O-YYYY PIC XXXX @41+4
    String codatecn1iS1,  // CODATECN-1I-S1 PIC X @45+1
    String codatecn1mm,  // CODATECN-1MM PIC XX @46+2
    String codatecn1iS2,  // CODATECN-1I-S2 PIC X @48+1
    String codatecn2yy,  // CODATECN-2YY PIC XX @49+2
    String codatecn2fil,  // CODATECN-2FIL PIC X(10) @51+10
    String codatecnOuttype,  // CODATECN-OUTTYPE PIC X @61+1
    String codatecn0utDate,  // CODATECN-0UT-DATE PIC X(20) @62+20
    String codatecn1oYyyy,  // CODATECN-1O-YYYY PIC XXXX @82+4
    String codatecn1oS1,  // CODATECN-1O-S1 PIC X @86+1
    String codatecn1oMm,  // CODATECN-1O-MM PIC XX @87+2
    String codatecn1oS2,  // CODATECN-1O-S2 PIC X @89+1
    String codatecn1oDd,  // CODATECN-1O-DD PIC XX @90+2
    String codatecn1ofil,  // CODATECN-1OFIL PIC X(10) @92+10
    String codatecn2oYyyy,  // CODATECN-2O-YYYY PIC XXXX @102+4
    String codatecn2oMm,  // CODATECN-2O-MM PIC XX @106+2
    String codatecn2oDd,  // CODATECN-2O-DD PIC XX @108+2
    String codatecn2ofil,  // CODATECN-2OFIL PIC X(12) @110+12
    String codatecnErrorMsg  // CODATECN-ERROR-MSG PIC X(38) @122+38
) {}
