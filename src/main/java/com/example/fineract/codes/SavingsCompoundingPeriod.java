package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code interestCompoundingPeriodType} on a savings product. */
public enum SavingsCompoundingPeriod {

    DAILY(1),
    MONTHLY(4),
    QUARTERLY(5),
    BIANNUAL(6),
    ANNUAL(7);

    private final int id;

    SavingsCompoundingPeriod(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
