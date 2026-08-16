package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code interestCalculationDaysInYearType} on a savings product.
 *
 * <p>Narrower than the loan-side {@link DaysInYear}: savings products accept
 * only the 360- and 365-day conventions, with no "actual" option.
 */
public enum SavingsDaysInYear {

    DAYS_360(360),
    DAYS_365(365);

    private final int id;

    SavingsDaysInYear(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
