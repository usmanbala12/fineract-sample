package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code daysInYearType} on a loan product. The id is the day count itself, except for ACTUAL. */
public enum DaysInYear {

    ACTUAL(1),
    DAYS_360(360),
    DAYS_364(364),
    DAYS_365(365);

    private final int id;

    DaysInYear(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
