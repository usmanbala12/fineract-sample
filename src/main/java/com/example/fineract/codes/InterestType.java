package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * {@code interestType}.
 *
 * <p>Note the ordering: declining balance is 0 and flat is 1, which is the
 * opposite of what most people guess. Getting it backwards produces a loan that
 * looks plausible and charges the wrong interest.
 */
public enum InterestType {

    DECLINING_BALANCE(0),
    FLAT(1);

    private final int id;

    InterestType(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
