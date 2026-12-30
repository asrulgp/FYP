package com.example.s_helper.finance.core;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Provides shared date and period operations for the
 * Financial Management module.
 *
 * Financial calendar dates are handled independently
 * from time-of-day and timestamp information.
 */
public final class FinancialDateUtils {

    private FinancialDateUtils() {
        // Prevent instantiation of this utility class.
    }

    /**
     * Validates an inclusive financial date range.
     *
     * @param startDate first date of the range
     * @param endDate last date of the range
     * @throws IllegalArgumentException if the date range is invalid
     */
    public static void validateDateRange(
            LocalDate startDate,
            LocalDate endDate
    ) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException(
                    "Start date and end date are required."
            );
        }

        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException(
                    "End date cannot be before start date."
            );
        }
    }

    /**
     * Calculates the number of calendar days in an inclusive date range.
     *
     * @param startDate first date of the range
     * @param endDate last date of the range
     * @return total number of days, including both dates
     * @throws IllegalArgumentException if the date range is invalid
     */
    public static long calculateInclusiveDays(
            LocalDate startDate,
            LocalDate endDate
    ) {
        validateDateRange(startDate, endDate);

        return ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    /**
     * Calculates the inclusive end date of a period.
     *
     * @param startDate first date of the period
     * @param durationDays total number of calendar days
     * @return inclusive end date
     * @throws IllegalArgumentException if the input is invalid
     */
    public static LocalDate calculatePeriodEndDate(
            LocalDate startDate,
            long durationDays
    ) {
        if (startDate == null) {
            throw new IllegalArgumentException(
                    "Start date is required."
            );
        }

        if (durationDays <= 0) {
            throw new IllegalArgumentException(
                    "Period duration must be at least one day."
            );
        }

        return startDate.plusDays(durationDays - 1);
    }

    /**
     * Determines whether two inclusive date ranges overlap.
     *
     * @param firstStartDate start date of the first range
     * @param firstEndDate end date of the first range
     * @param secondStartDate start date of the second range
     * @param secondEndDate end date of the second range
     * @return true if the ranges share at least one calendar day
     * @throws IllegalArgumentException if either range is invalid
     */
    public static boolean doDateRangesOverlap(
            LocalDate firstStartDate,
            LocalDate firstEndDate,
            LocalDate secondStartDate,
            LocalDate secondEndDate
    ) {
        validateDateRange(firstStartDate, firstEndDate);
        validateDateRange(secondStartDate, secondEndDate);

        return !firstEndDate.isBefore(secondStartDate)
                && !secondEndDate.isBefore(firstStartDate);
    }

    /**
     * Determines whether a date belongs to an inclusive date range.
     *
     * @param date date to be checked
     * @param startDate first date of the range
     * @param endDate last date of the range
     * @return true if the date is within the range
     * @throws IllegalArgumentException if any input is invalid
     */
    public static boolean isDateWithinRange(
            LocalDate date,
            LocalDate startDate,
            LocalDate endDate
    ) {
        validateDateRange(startDate, endDate);

        if (date == null) {
            throw new IllegalArgumentException(
                    "Date is required."
            );
        }

        return !date.isBefore(startDate)
                && !date.isAfter(endDate);
    }
}