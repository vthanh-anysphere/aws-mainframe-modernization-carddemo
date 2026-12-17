package com.example.modernization.shared.record;

/**
 * CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy:19-46): the navigation state every CardDemo
 * screen passes on XCTL/RETURN. Alphanumeric fields keep their COBOL width (space padded);
 * numeric fields are unsigned display numbers.
 */
public record CardDemoCommArea(
        String fromTranId,
        String fromProgram,
        String toTranId,
        String toProgram,
        String userId,
        String userType,
        int pgmContext,
        long custId,
        String custFname,
        String custMname,
        String custLname,
        long acctId,
        String acctStatus,
        long cardNum,
        String lastMap,
        String lastMapset) {

    public static final String USER_TYPE_ADMIN = "A";
    public static final String USER_TYPE_USER = "U";
    public static final int PGM_ENTER = 0;
    public static final int PGM_REENTER = 1;

    /** INITIALIZE CARDDEMO-COMMAREA: spaces and zeros. */
    public static CardDemoCommArea initial() {
        return new CardDemoCommArea("    ", "        ", "    ", "        ", "        ", " ", 0,
                0L, " ".repeat(25), " ".repeat(25), " ".repeat(25), 0L, " ", 0L, " ".repeat(7), " ".repeat(7));
    }

    public CardDemoCommArea withFrom(String tranId, String program) {
        return new CardDemoCommArea(tranId, program, toTranId, toProgram, userId, userType, pgmContext,
                custId, custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommArea withTo(String tranId, String program) {
        return new CardDemoCommArea(fromTranId, fromProgram, tranId, program, userId, userType, pgmContext,
                custId, custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommArea withUserType(String type) {
        return new CardDemoCommArea(fromTranId, fromProgram, toTranId, toProgram, userId, type, pgmContext,
                custId, custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommArea withPgmContext(int context) {
        return new CardDemoCommArea(fromTranId, fromProgram, toTranId, toProgram, userId, userType, context,
                custId, custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommArea withLastMap(String map, String mapset) {
        return new CardDemoCommArea(fromTranId, fromProgram, toTranId, toProgram, userId, userType, pgmContext,
                custId, custFname, custMname, custLname, acctId, acctStatus, cardNum, map, mapset);
    }

    public CardDemoCommArea withAccount(long acct, String status, long card) {
        return new CardDemoCommArea(fromTranId, fromProgram, toTranId, toProgram, userId, userType, pgmContext,
                custId, custFname, custMname, custLname, acct, status, card, lastMap, lastMapset);
    }
}
