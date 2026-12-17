package com.example.modernization.shared.record;

/**
 * COCOM01Y CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy): the session context every CICS screen
 * passes on XCTL. Mutable on purpose: legacy programs update it field by field.
 */
public class CardDemoCommarea {
    public static final char USER_TYPE_ADMIN = 'A';
    public static final char USER_TYPE_USER = 'U';
    public static final int PGM_ENTER = 0;
    public static final int PGM_REENTER = 1;

    public String fromTranid = "";
    public String fromProgram = "";
    public String toTranid = "";
    public String toProgram = "";
    public String userId = "";
    public char userType = ' ';
    public int pgmContext = PGM_ENTER;
    public long custId;
    public String custFname = "";
    public String custMname = "";
    public String custLname = "";
    public long acctId;
    public String acctStatus = "";
    public long cardNum;
    public String lastMap = "";
    public String lastMapset = "";

    public boolean isEnter() {
        return pgmContext == PGM_ENTER;
    }

    public CardDemoCommarea copy() {
        CardDemoCommarea c = new CardDemoCommarea();
        c.fromTranid = fromTranid;
        c.fromProgram = fromProgram;
        c.toTranid = toTranid;
        c.toProgram = toProgram;
        c.userId = userId;
        c.userType = userType;
        c.pgmContext = pgmContext;
        c.custId = custId;
        c.custFname = custFname;
        c.custMname = custMname;
        c.custLname = custLname;
        c.acctId = acctId;
        c.acctStatus = acctStatus;
        c.cardNum = cardNum;
        c.lastMap = lastMap;
        c.lastMapset = lastMapset;
        return c;
    }
}
