package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code daysInMonthType} on a loan product.
 *
 * <p>The id 30 is Fineract's {@code days360} option — a 30-day month in a
 * 360-day year — not "thirty days" in any other sense. Named for what the
 * platform calls it rather than for the number.
 */
public enum DaysInMonth {

    ACTUAL(1),
    DAYS_360(30);

    private final int id;

    DaysInMonth(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
