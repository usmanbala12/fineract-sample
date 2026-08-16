package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code interestPostingPeriodType} on a savings product — how often accrued
 * interest is actually credited to the account.
 *
 * <p>Shares the daily/monthly/quarterly ids with
 * {@link SavingsCompoundingPeriod} but adds the anniversary variants, which
 * post relative to the account's own opening date rather than the calendar.
 */
public enum SavingsPostingPeriod {

    DAILY(1),
    MONTHLY(4),
    QUARTERLY(5),
    BIANNUAL(6),
    ANNUAL(7),
    ANNIVERSARY_MONTHLY(8),
    ANNIVERSARY_QUARTERLY(9),
    ANNIVERSARY_BIANNUAL(10),
    ANNIVERSARY_ANNUAL(11);

    private final int id;

    SavingsPostingPeriod(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
