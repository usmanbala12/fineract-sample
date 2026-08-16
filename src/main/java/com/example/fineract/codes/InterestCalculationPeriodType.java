package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code interestCalculationPeriodType} — the period interest is computed over. */
public enum InterestCalculationPeriodType {

    DAILY(0),
    SAME_AS_REPAYMENT_PERIOD(1);

    private final int id;

    InterestCalculationPeriodType(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
