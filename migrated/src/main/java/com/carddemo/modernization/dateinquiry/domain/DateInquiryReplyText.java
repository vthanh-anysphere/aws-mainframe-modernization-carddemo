package com.carddemo.modernization.dateinquiry.domain;

import com.carddemo.modernization.platform.cobol.BusinessRule;
import java.time.LocalDateTime;

/**
 * The reply CODATE01 builds for every request (4000-PROCESS-REQUEST-REPLY, CODATE01.cbl:339-361): the clock value
 * formatted by EXEC CICS FORMATTIME into WS-MMDDYYYY PIC X(10) and WS-TIME PIC X(8) (CODATE01.cbl:37-38, 347-353),
 * then STRING ... DELIMITED BY SIZE into REPLY-MESSAGE PIC X(1000), which was cleared to spaces first.
 */
public final class DateInquiryReplyText {

    /** MQ-BUFFER / REPLY-MESSAGE PIC X(1000) (CODATE01.cbl:50, 107); MQ-BUFFER-LENGTH is always 1000. */
    public static final int MESSAGE_LENGTH = 1000;
    /** STRING literal, CODATE01.cbl:355. */
    public static final String DATE_LABEL = "SYSTEM DATE : ";
    /** STRING literal, CODATE01.cbl:356. */
    public static final String TIME_LABEL = "SYSTEM TIME : ";
    /** DATESEP('-'), CODATE01.cbl:350. */
    public static final char DATE_SEPARATOR = '-';

    private DateInquiryReplyText() {
    }

    /**
     * WS-MMDDYYYY: FORMATTIME MMDDYYYY with DATESEP('-'), month-day-year, 10 characters.
     */
    @BusinessRule("BR-CODATE01-010")
    public static String mmDdYyyy(LocalDateTime clockValue) {
        return two(clockValue.getMonthValue()) + DATE_SEPARATOR + two(clockValue.getDayOfMonth()) + DATE_SEPARATOR
                + four(clockValue.getYear());
    }

    /**
     * WS-TIME: FORMATTIME TIME with TIMESEP and no argument, so the separator is the CICS default
     * (CODATE01.cbl:351-352). The character is configuration because the export does not state the default.
     */
    @BusinessRule("BR-CODATE01-010")
    public static String time(LocalDateTime clockValue, char timeSeparator) {
        return two(clockValue.getHour()) + timeSeparator + two(clockValue.getMinute()) + timeSeparator
                + two(clockValue.getSecond());
    }

    /**
     * The 1,000-byte reply: 'SYSTEM DATE : ' + MM-DD-YYYY + 'SYSTEM TIME : ' + time (46 characters, no space between
     * the date and the second label), then the spaces REPLY-MESSAGE was cleared to.
     */
    @BusinessRule({"BR-CODATE01-011", "BR-CODATE01-014"})
    public static String compose(LocalDateTime clockValue, char timeSeparator) {
        return padToMessage(DATE_LABEL + mmDdYyyy(clockValue) + TIME_LABEL + time(clockValue, timeSeparator));
    }

    /** MOVE of a shorter area into the 1,000-byte MQ-BUFFER: space-filled on the right, cut at 1,000. */
    @BusinessRule("BR-CODATE01-014")
    public static String padToMessage(String text) {
        if (text.length() >= MESSAGE_LENGTH) {
            return text.substring(0, MESSAGE_LENGTH);
        }
        return text + " ".repeat(MESSAGE_LENGTH - text.length());
    }

    private static String two(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }

    private static String four(int value) {
        String digits = Integer.toString(value);
        return "0".repeat(Math.max(0, 4 - digits.length())) + digits;
    }
}
