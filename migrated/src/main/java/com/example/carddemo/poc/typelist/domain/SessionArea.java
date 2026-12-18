package com.example.carddemo.poc.typelist.domain;

import com.example.carddemo.platform.cobol.FixedRecord;
import java.math.BigDecimal;

/**
 * CARDDEMO-COMMAREA (app/cpy/COCOM01Y.cpy), held as the shared 160-byte record so every field this program does not
 * touch (user id, customer, account and card context) passes through byte for byte. The record's layout is the
 * shared contract {@code CopybookLayouts.CARDDEMO_COMMAREA}, supplied by the adapter.
 */
public record SessionArea(FixedRecord area) {

    public static final String FROM_TRANID = "CDEMO-FROM-TRANID";
    public static final String FROM_PROGRAM = "CDEMO-FROM-PROGRAM";
    public static final String TO_TRANID = "CDEMO-TO-TRANID";
    public static final String TO_PROGRAM = "CDEMO-TO-PROGRAM";
    public static final String USER_TYPE = "CDEMO-USER-TYPE";
    public static final String PGM_CONTEXT = "CDEMO-PGM-CONTEXT";
    public static final String LAST_MAP = "CDEMO-LAST-MAP";
    public static final String LAST_MAPSET = "CDEMO-LAST-MAPSET";

    /** CDEMO-USRTYP-ADMIN VALUE 'A', CDEMO-USRTYP-USER VALUE 'U' (COCOM01Y.cpy). */
    public static final String USER_TYPE_ADMIN = "A";
    public static final String USER_TYPE_USER = "U";

    /** INITIALIZE CARDDEMO-COMMAREA: spaces and zeros, so the context becomes 0 (CDEMO-PGM-ENTER). */
    public SessionArea initialized() {
        return new SessionArea(area.layout().blank());
    }

    public String fromTranid() {
        return area.text(FROM_TRANID);
    }

    public String fromProgram() {
        return area.text(FROM_PROGRAM);
    }

    public String toTranid() {
        return area.text(TO_TRANID);
    }

    public String toProgram() {
        return area.text(TO_PROGRAM);
    }

    public String userType() {
        return area.text(USER_TYPE);
    }

    public String lastMap() {
        return area.text(LAST_MAP);
    }

    public String lastMapset() {
        return area.text(LAST_MAPSET);
    }

    /** CDEMO-PGM-ENTER VALUE 0. */
    public boolean isPgmEnter() {
        return area.number(PGM_CONTEXT).signum() == 0;
    }

    /** CDEMO-PGM-REENTER VALUE 1. */
    public boolean isPgmReenter() {
        return area.number(PGM_CONTEXT).compareTo(BigDecimal.ONE) == 0;
    }

    public SessionArea withFromTranid(String value) {
        return new SessionArea(area.withText(FROM_TRANID, value));
    }

    public SessionArea withFromProgram(String value) {
        return new SessionArea(area.withText(FROM_PROGRAM, value));
    }

    public SessionArea withToTranid(String value) {
        return new SessionArea(area.withText(TO_TRANID, value));
    }

    public SessionArea withToProgram(String value) {
        return new SessionArea(area.withText(TO_PROGRAM, value));
    }

    public SessionArea withUserType(String value) {
        return new SessionArea(area.withText(USER_TYPE, value));
    }

    public SessionArea withLastMap(String value) {
        return new SessionArea(area.withText(LAST_MAP, value));
    }

    public SessionArea withLastMapset(String value) {
        return new SessionArea(area.withText(LAST_MAPSET, value));
    }

    /** SET CDEMO-PGM-ENTER TO TRUE. */
    public SessionArea withPgmEnter() {
        return new SessionArea(area.withNumber(PGM_CONTEXT, BigDecimal.ZERO));
    }
}
