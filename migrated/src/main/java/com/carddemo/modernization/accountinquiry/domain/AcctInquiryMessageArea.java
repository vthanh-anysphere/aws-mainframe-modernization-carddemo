package com.carddemo.modernization.accountinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import com.carddemo.modernization.platform.cobol.ZonedDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * The 1,000-byte message areas of COACCT01: MQ-BUFFER, REQUEST-MESSAGE, REPLY-MESSAGE and ERROR-MESSAGE, all
 * PIC X(1000) (COACCT01.cbl:49-50,105-108). Messages are single-byte text; amounts use the trailing overpunch of the
 * account data (modernization/data/shared/DATA_MAPPING.md, Conversion).
 */
public final class AcctInquiryMessageArea {

    /** PIC X(1000) and MQ-BUFFER-LENGTH 1000 (COACCT01.cbl:49,342,468,507). */
    public static final int LENGTH = 1000;

    static final Charset CHARSET = StandardCharsets.ISO_8859_1;
    static final ZonedDecimal.Convention ZONED = ZonedDecimal.Convention.ASCII_OVERPUNCH;

    private AcctInquiryMessageArea() {
    }

    /** MOVE of a shorter alphanumeric item into a PIC X(1000) area: left-justified, space-filled, cut on the right. */
    @BusinessRule("BR-COACCT01-018")
    public static String fill(String text) {
        if (text.length() >= LENGTH) {
            return text.substring(0, LENGTH);
        }
        return text + " ".repeat(LENGTH - text.length());
    }
}
