package com.carddemo.modernization.shared.domain;

/**
 * CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy), the area every CardDemo online program passes on XCTL/RETURN.
 * Text fields keep their PIC X widths; numeric fields are the PIC 9 values.
 */
public record CardDemoCommarea(
        String fromTranid,
        String fromProgram,
        String toTranid,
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

    /** 88 CDEMO-USRTYP-ADMIN VALUE 'A'. */
    public static final String USER_TYPE_ADMIN = "A";
    /** 88 CDEMO-USRTYP-USER VALUE 'U'. */
    public static final String USER_TYPE_USER = "U";
    /** 88 CDEMO-PGM-ENTER VALUE 0. */
    public static final int PGM_ENTER = 0;
    /** 88 CDEMO-PGM-REENTER VALUE 1. */
    public static final int PGM_REENTER = 1;

    /** The area after INITIALIZE: spaces and zeros. */
    public static CardDemoCommarea initial() {
        return new CardDemoCommarea("    ", " ".repeat(8), "    ", " ".repeat(8), " ".repeat(8), " ", 0, 0, " ".repeat(25),
                " ".repeat(25), " ".repeat(25), 0, " ", 0, " ".repeat(7), " ".repeat(7));
    }

    public boolean isAdmin() {
        return USER_TYPE_ADMIN.equals(userType);
    }

    public CardDemoCommarea withNavigation(String newFromTranid, String newFromProgram, String newToTranid, String newToProgram) {
        return new CardDemoCommarea(newFromTranid, newFromProgram, newToTranid, newToProgram, userId, userType, pgmContext, custId,
                custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommarea withUserType(String newUserType) {
        return new CardDemoCommarea(fromTranid, fromProgram, toTranid, toProgram, userId, newUserType, pgmContext, custId,
                custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommarea withPgmContext(int newPgmContext) {
        return new CardDemoCommarea(fromTranid, fromProgram, toTranid, toProgram, userId, userType, newPgmContext, custId,
                custFname, custMname, custLname, acctId, acctStatus, cardNum, lastMap, lastMapset);
    }

    public CardDemoCommarea withLastMap(String newLastMap, String newLastMapset) {
        return new CardDemoCommarea(fromTranid, fromProgram, toTranid, toProgram, userId, userType, pgmContext, custId,
                custFname, custMname, custLname, acctId, acctStatus, cardNum, newLastMap, newLastMapset);
    }
}
