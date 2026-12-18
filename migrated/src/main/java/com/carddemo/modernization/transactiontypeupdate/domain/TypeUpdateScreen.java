package com.carddemo.modernization.transactiontypeupdate.domain;

/**
 * The output map CTRTUPAO of mapset COTRTUP (app/app-transaction-type-db2/cpy-bms/COTRTUP.cpy,
 * bms/COTRTUP.bms) as SEND MAP ... ERASE CURSOR sends it. Data fields keep their widths; a field the program did not
 * move anything into is LOW-VALUES (BMS then shows the map's initial value).
 */
public record TypeUpdateScreen(
        String title01,
        String title02,
        String tranName,
        String programName,
        String currentDate,
        String currentTime,
        String typeCode,
        TypeUpdateAttribute typeCodeAttribute,
        TypeUpdateColor typeCodeColor,
        String description,
        TypeUpdateAttribute descriptionAttribute,
        TypeUpdateColor descriptionColor,
        String infoMessage,
        TypeUpdateAttribute infoMessageAttribute,
        String errorMessage,
        TypeUpdateAttribute functionKeysAttribute,
        TypeUpdateAttribute deleteKeyAttribute,
        TypeUpdateAttribute saveKeyAttribute,
        TypeUpdateAttribute cancelKeyAttribute,
        TypeUpdateField cursor) {

    /** TRTYPCDO X(2), TRTYDSCO X(50), INFOMSGO X(45), ERRMSGO X(78). */
    public static final int TYPE_WIDTH = 2;
    public static final int DESCRIPTION_WIDTH = 50;
    public static final int INFO_WIDTH = 45;
    public static final int ERROR_WIDTH = 78;

    /** 'ENTER=Process F3=Exit' is shown unless its attribute is dark. */
    public boolean showsEnterAndExit() {
        return functionKeysAttribute != TypeUpdateAttribute.DARK;
    }

    /** 'F4=Delete', 'F5=Save' and 'F12=Cancel' are dark in the map and shown only when the program brightens them. */
    public boolean showsDelete() {
        return deleteKeyAttribute == TypeUpdateAttribute.AUTOSKIP_BRIGHT;
    }

    public boolean showsSave() {
        return saveKeyAttribute == TypeUpdateAttribute.AUTOSKIP_BRIGHT;
    }

    public boolean showsCancel() {
        return cancelKeyAttribute == TypeUpdateAttribute.AUTOSKIP_BRIGHT;
    }

    /** The code field can be typed into: the program made it unprotected. */
    public boolean typeCodeEditable() {
        return typeCodeAttribute == TypeUpdateAttribute.UNPROTECTED_FSET;
    }

    public boolean descriptionEditable() {
        return descriptionAttribute == TypeUpdateAttribute.UNPROTECTED_FSET;
    }
}
