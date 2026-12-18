package com.example.carddemo.poc.typeupdate.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.RecordLayout;
import java.math.BigDecimal;

/**
 * CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy) as the shared layout {@code shared.adapter.record.CopybookLayouts
 * .CARDDEMO_COMMAREA} decodes it. The record keeps every byte it received, so fields this program does not touch
 * pass through unchanged; this class only names the fields and 88-levels COTRTUPC uses.
 */
public record CardDemoArea(FixedRecord area) {

    static final String FROM_TRANID = "CDEMO-FROM-TRANID";
    static final String FROM_PROGRAM = "CDEMO-FROM-PROGRAM";
    static final String TO_TRANID = "CDEMO-TO-TRANID";
    static final String TO_PROGRAM = "CDEMO-TO-PROGRAM";
    static final String USER_TYPE = "CDEMO-USER-TYPE";
    static final String PGM_CONTEXT = "CDEMO-PGM-CONTEXT";
    static final String ACCT_ID = "CDEMO-ACCT-ID";
    static final String ACCT_STATUS = "CDEMO-ACCT-STATUS";
    static final String CARD_NUM = "CDEMO-CARD-NUM";
    static final String LAST_MAP = "CDEMO-LAST-MAP";
    static final String LAST_MAPSET = "CDEMO-LAST-MAPSET";

    /** LIT-ADMINPGM, LIT-ADMINTRANID, LIT-LISTTPGM and this program's literals (COTRTUPC.cbl:201-218). */
    public static final String ADMIN_PROGRAM = "COADM01C";
    public static final String ADMIN_TRANID = "CA00";
    public static final String LIST_PROGRAM = "COTRTLIC";
    static final String THIS_TRANID = "CTTU";
    static final String THIS_PROGRAM = "COTRTUPC";
    static final String THIS_MAPSET = "COTRTUP ";
    static final String THIS_MAP = "CTRTUPA";
    /** 88 CDEMO-USRTYP-ADMIN VALUE 'A' (app/cpy/COCOM01Y.cpy). */
    static final String USER_TYPE_ADMIN = "A";

    /** INITIALIZE CARDDEMO-COMMAREA: spaces, numeric items zero (so the context is CDEMO-PGM-ENTER). */
    public static CardDemoArea initialized(RecordLayout layout) {
        return new CardDemoArea(layout.blank());
    }

    /**
     * The working-storage copy before anything is moved into it. COCOM01Y has no VALUE clauses; this assumes the
     * region delivers it as LOW-VALUES (MIGRATION_NOTES.md, assumption for BR-COTRTUPC-002).
     */
    public static CardDemoArea uninitialised(RecordLayout layout) {
        return new CardDemoArea(layout.read(new byte[layout.length()]));
    }

    public String fromTranid() {
        return area.text(FROM_TRANID);
    }

    public String fromProgram() {
        return area.text(FROM_PROGRAM);
    }

    public String toProgram() {
        return area.text(TO_PROGRAM);
    }

    /** 88 CDEMO-PGM-ENTER VALUE 0 on PIC 9(01): compared as the stored digit, so a non-digit byte is neither. */
    public boolean isPgmEnter() {
        return area.text(PGM_CONTEXT).equals("0");
    }

    public boolean isPgmReenter() {
        return area.text(PGM_CONTEXT).equals("1");
    }

    public CardDemoArea withPgmEnter() {
        return new CardDemoArea(area.withNumber(PGM_CONTEXT, BigDecimal.ZERO));
    }

    public CardDemoArea withPgmReenter() {
        return new CardDemoArea(area.withNumber(PGM_CONTEXT, BigDecimal.ONE));
    }

    /** CDEMO-FROM-PROGRAM compared with an X(8) literal. */
    public boolean isFromProgram(String program) {
        return fromProgram().equals(Alphanumeric.move(program, 8));
    }

    /**
     * The F3 branch of 0000-MAIN (COTRTUPC.cbl:429-451): go back to the recorded caller, or to the admin menu when
     * none is recorded, and record this program as the caller. LIT-THISMAPSET X(8) 'COTRTUP ' is cut to the X(7)
     * CDEMO-LAST-MAPSET.
     */
    @BusinessRule("BR-COTRTUPC-007")
    public CardDemoArea forExit() {
        String toTranid = isLowValuesOrSpaces(fromTranid()) ? ADMIN_TRANID : fromTranid();
        String toProgram = isLowValuesOrSpaces(fromProgram()) ? ADMIN_PROGRAM : fromProgram();
        return withText(TO_TRANID, toTranid)
                .withText(TO_PROGRAM, toProgram)
                .withText(FROM_TRANID, THIS_TRANID)
                .withText(FROM_PROGRAM, THIS_PROGRAM)
                .withText(USER_TYPE, USER_TYPE_ADMIN)
                .withPgmEnter()
                .withText(LAST_MAPSET, THIS_MAPSET)
                .withText(LAST_MAP, THIS_MAP);
    }

    /** INITIALIZE CDEMO-ACCT-ID on the initial screen (COTRTUPC.cbl:471-473). */
    @BusinessRule("BR-COTRTUPC-008")
    public CardDemoArea withAccountIdCleared() {
        return withZero(ACCT_ID);
    }

    /**
     * 2000-DECIDE-ACTION WHEN TTUP-CHANGES-OKAYED-AND-DONE (COTRTUPC.cbl:1065-1072). Unreachable in the legacy flow,
     * kept so the decision table stays complete.
     */
    @BusinessRule("BR-COTRTUPC-045")
    public CardDemoArea afterSavedWithoutCaller() {
        if (!isLowValuesOrSpaces(fromTranid())) {
            return this;
        }
        return withZero(ACCT_ID).withZero(CARD_NUM).withText(ACCT_STATUS, Alphanumeric.lowValues(1));
    }

    private static boolean isLowValuesOrSpaces(String value) {
        return Alphanumeric.isLowValues(value) || Alphanumeric.isSpaces(value);
    }

    public CardDemoArea withText(String field, String value) {
        return new CardDemoArea(area.withText(field, value));
    }

    public CardDemoArea withZero(String field) {
        return new CardDemoArea(area.withNumber(field, BigDecimal.ZERO));
    }

    public String text(String field) {
        return area.text(field);
    }

    public BigDecimal number(String field) {
        return area.number(field);
    }
}
