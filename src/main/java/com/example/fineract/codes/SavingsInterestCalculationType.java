package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code interestCalculationType} on a savings product — the balance interest is computed on. */
public enum SavingsInterestCalculationType {

    DAILY_BALANCE(1),
    AVERAGE_DAILY_BALANCE(2);

    private final int id;

    SavingsInterestCalculationType(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
