package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code interestRateFrequencyType}.
 *
 * <p>A separate type from {@link PeriodFrequency} despite the overlapping
 * numbers: this one starts at months, and there is no "per day" rate. Sharing
 * one enum would let {@code DAYS} be passed where Fineract rejects it.
 */
public enum InterestRateFrequency {

    MONTHS(2),
    YEARS(3),
    WHOLE_TERM(4);

    private final int id;

    InterestRateFrequency(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
