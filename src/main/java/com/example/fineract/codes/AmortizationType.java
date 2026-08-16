package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code amortizationType} — how principal is spread across instalments. */
public enum AmortizationType {

    EQUAL_PRINCIPAL(0),
    EQUAL_INSTALLMENTS(1);

    private final int id;

    AmortizationType(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
