package com.example.fineract.client;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Fineract expects dates as strings paired with an explicit {@code dateFormat}
 * and {@code locale} in every request body. We standardise on one format.
 */
public final class FineractDates {

    public static final String DATE_FORMAT = "dd MMMM yyyy";
    public static final String LOCALE = "en";

    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern(DATE_FORMAT, Locale.ENGLISH);

    private FineractDates() {
    }

    public static String format(LocalDate date) {
        return date.format(FORMATTER);
    }

    public static String today() {
        return format(LocalDate.now());
    }
}
