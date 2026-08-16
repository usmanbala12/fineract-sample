package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The frequency codes Fineract reuses for {@code repaymentFrequencyType} and
 * {@code loanTermFrequencyType}.
 */
public enum PeriodFrequency {

    DAYS(0),
    WEEKS(1),
    MONTHS(2),
    YEARS(3);

    private final int id;

    PeriodFrequency(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
