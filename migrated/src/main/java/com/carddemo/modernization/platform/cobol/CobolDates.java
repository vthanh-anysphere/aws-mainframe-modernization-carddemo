package com.carddemo.modernization.platform.cobol;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Legacy date encodings. Two-digit years always need an explicit {@link CenturyWindow}: the window is a business
 * rule with its own id and approval, never a default. Day counts follow the intrinsic functions
 * (INTEGER-OF-DATE: 1601-01-01 is day 1) and Language Environment (Lilian: 1582-10-15 is day 1).
 */
public final class CobolDates {

    private static final LocalDate INTEGER_OF_DATE_EPOCH = LocalDate.of(1600, 12, 31);
    private static final LocalDate LILIAN_EPOCH = LocalDate.of(1582, 10, 14);

    /** A 100-year window: two-digit year yy maps into [firstYear, firstYear + 99]. */
    public record CenturyWindow(int firstYear) {
        public int expand(int twoDigitYear) {
            if (twoDigitYear < 0 || twoDigitYear > 99) {
                throw new IllegalArgumentException("two-digit year out of range: " + twoDigitYear);
            }
            int century = firstYear - Math.floorMod(firstYear, 100);
            int year = century + twoDigitYear;
            return year < firstYear ? year + 100 : year;
        }
    }

    private CobolDates() {
    }

    /** {@code PIC 9(8)} CCYYMMDD. */
    public static LocalDate fromCcyymmdd(int ccyymmdd) {
        return LocalDate.of(ccyymmdd / 10000, ccyymmdd / 100 % 100, ccyymmdd % 100);
    }

    public static int toCcyymmdd(LocalDate date) {
        return date.getYear() * 10000 + date.getMonthValue() * 100 + date.getDayOfMonth();
    }

    /** {@code PIC 9(6)} YYMMDD, as ACCEPT FROM DATE returns it. */
    public static LocalDate fromYymmdd(int yymmdd, CenturyWindow window) {
        return LocalDate.of(window.expand(yymmdd / 10000), yymmdd / 100 % 100, yymmdd % 100);
    }

    public static int toYymmdd(LocalDate date) {
        return date.getYear() % 100 * 10000 + date.getMonthValue() * 100 + date.getDayOfMonth();
    }

    /** {@code PIC 9(7)} CCYYDDD (Julian). */
    public static LocalDate fromCcyyddd(int ccyyddd) {
        return LocalDate.ofYearDay(ccyyddd / 1000, ccyyddd % 1000);
    }

    /** {@code PIC 9(5)} YYDDD, as ACCEPT FROM DAY returns it. */
    public static LocalDate fromYyddd(int yyddd, CenturyWindow window) {
        return LocalDate.ofYearDay(window.expand(yyddd / 1000), yyddd % 1000);
    }

    /** FUNCTION INTEGER-OF-DATE. */
    public static long integerOfDate(LocalDate date) {
        return ChronoUnit.DAYS.between(INTEGER_OF_DATE_EPOCH, date);
    }

    /** FUNCTION DATE-OF-INTEGER. */
    public static LocalDate dateOfInteger(long day) {
        return INTEGER_OF_DATE_EPOCH.plusDays(day);
    }

    /** Lilian day number (CEEDAYS). */
    public static long lilian(LocalDate date) {
        return ChronoUnit.DAYS.between(LILIAN_EPOCH, date);
    }

    /** CEEDATE from a Lilian day number. */
    public static LocalDate fromLilian(long day) {
        return LILIAN_EPOCH.plusDays(day);
    }
}
