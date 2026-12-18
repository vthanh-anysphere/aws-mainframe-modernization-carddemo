package com.carddemo.modernization.shared.domain;

/** Literal screen titles and common messages: app/cpy/COTTL01Y.cpy and app/cpy/CSMSG01Y.cpy, at their PIC widths
 * (a VALUE literal shorter than its PIC X is padded with spaces). */
public final class ScreenText {

    /** CCDA-TITLE01 PIC X(40). */
    public static final String TITLE01 = "      AWS Mainframe Modernization       ";
    /** CCDA-TITLE02 PIC X(40). */
    public static final String TITLE02 = "              CardDemo                  ";
    /** CCDA-THANK-YOU PIC X(40). */
    public static final String THANK_YOU_TITLE = "Thank you for using CCDA application... ";
    /** CCDA-MSG-THANK-YOU PIC X(50). */
    public static final String MSG_THANK_YOU = "Thank you for using CardDemo application...       ";
    /** CCDA-MSG-INVALID-KEY PIC X(50). */
    public static final String MSG_INVALID_KEY = "Invalid key pressed. Please see below...          ";

    private ScreenText() {
    }
}
