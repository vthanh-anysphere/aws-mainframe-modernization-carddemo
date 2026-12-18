package com.example.carddemo.poc.dateinquiry.domain;

import com.example.carddemo.platform.cobol.BusinessRule;
import com.example.carddemo.platform.cobol.CobolDates;
import com.example.carddemo.platform.cobol.CobolRounding;
import com.example.carddemo.platform.cobol.FixedRecord;
import com.example.carddemo.platform.cobol.PicNumber;
import com.example.carddemo.platform.cobol.RecordLayout;
import com.example.carddemo.platform.cobol.ZonedDecimal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * The reply of 4000-PROCESS-REQUEST-REPLY (app/app-vsam-mq/cbl/CODATE01.cbl:339-364): FORMATTIME of the task's
 * ASKTIME into WS-MMDDYYYY and WS-TIME, then STRING 'SYSTEM DATE : ' WS-MMDDYYYY 'SYSTEM TIME : ' WS-TIME into
 * REPLY-MESSAGE PIC X(1000), which was cleared to spaces first.
 */
public final class DateReply {

    /** FORMATTIME MMDDYYYY with DATESEP('-') (CODATE01.cbl:349-350) into WS-MMDDYYYY PIC X(10) (CODATE01.cbl:37). */
    static final RecordLayout WS_MMDDYYYY = RecordLayout.builder("WS-MMDDYYYY", 10, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("MM", 0, "9(2)")
            .alphanumeric("DATESEP-1", 2, 1)
            .display("DD", 3, "9(2)")
            .alphanumeric("DATESEP-2", 5, 1)
            .display("YYYY", 6, "9(4)")
            .build();

    /** FORMATTIME TIME with TIMESEP (CODATE01.cbl:351-352) into WS-TIME PIC X(8) (CODATE01.cbl:38). */
    static final RecordLayout WS_TIME = RecordLayout.builder("WS-TIME", 8, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .display("HH", 0, "9(2)")
            .alphanumeric("TIMESEP-1", 2, 1)
            .display("MM", 3, "9(2)")
            .alphanumeric("TIMESEP-2", 5, 1)
            .display("SS", 6, "9(2)")
            .build();

    static final RecordLayout REPLY_MESSAGE = RecordLayout.builder("REPLY-MESSAGE", ErrorDisplay.MESSAGE_LENGTH, StandardCharsets.US_ASCII,
                    ZonedDecimal.Convention.ASCII_OVERPUNCH)
            .alphanumeric("REPLY-MESSAGE", 0, ErrorDisplay.MESSAGE_LENGTH)
            .build();

    /** DATESEP('-') (CODATE01.cbl:350). */
    static final String DATE_SEPARATOR = "-";

    private static final PicNumber TWO_DIGITS = PicNumber.of("9(2)");
    private static final PicNumber FOUR_DIGITS = PicNumber.of("9(4)");

    private DateReply() {
    }

    /** The 1000-character reply for the time the task asked CICS for. */
    @BusinessRule("BR-CODATE01-006")
    public static String of(LocalDateTime askTime, String timeSeparator) {
        String text = "SYSTEM DATE : " + mmddyyyy(askTime.toLocalDate()) + "SYSTEM TIME : " + time(askTime.toLocalTime(), timeSeparator);
        return new String(REPLY_MESSAGE.blank().withText("REPLY-MESSAGE", text).toBytes(), StandardCharsets.US_ASCII);
    }

    /** MM-DD-YYYY, 10 characters. */
    @BusinessRule("BR-CODATE01-005")
    public static String mmddyyyy(LocalDate date) {
        int ccyymmdd = CobolDates.toCcyymmdd(date);
        FixedRecord r = WS_MMDDYYYY.blank()
                .withMoney("MM", TWO_DIGITS.store(BigDecimal.valueOf(ccyymmdd / 100 % 100), CobolRounding.TRUNCATION))
                .withText("DATESEP-1", DATE_SEPARATOR)
                .withMoney("DD", TWO_DIGITS.store(BigDecimal.valueOf(ccyymmdd % 100), CobolRounding.TRUNCATION))
                .withText("DATESEP-2", DATE_SEPARATOR)
                .withMoney("YYYY", FOUR_DIGITS.store(BigDecimal.valueOf(ccyymmdd / 10000), CobolRounding.TRUNCATION));
        return new String(r.toBytes(), StandardCharsets.US_ASCII);
    }

    /** Hours, minutes and seconds with the TIMESEP separator, 8 characters; 24-hour clock assumed (open question). */
    @BusinessRule("BR-CODATE01-005")
    public static String time(LocalTime time, String timeSeparator) {
        FixedRecord r = WS_TIME.blank()
                .withMoney("HH", TWO_DIGITS.store(BigDecimal.valueOf(time.getHour()), CobolRounding.TRUNCATION))
                .withText("TIMESEP-1", timeSeparator)
                .withMoney("MM", TWO_DIGITS.store(BigDecimal.valueOf(time.getMinute()), CobolRounding.TRUNCATION))
                .withText("TIMESEP-2", timeSeparator)
                .withMoney("SS", TWO_DIGITS.store(BigDecimal.valueOf(time.getSecond()), CobolRounding.TRUNCATION));
        return new String(r.toBytes(), StandardCharsets.US_ASCII);
    }
}
