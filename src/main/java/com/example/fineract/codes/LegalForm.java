package com.example.fineract.codes;

import com.fasterxml.jackson.annotation.JsonValue;

/** {@code legalFormId} on a client. */
public enum LegalForm {

    PERSON(1),
    ENTITY(2);

    private final int id;

    LegalForm(int id) {
        this.id = id;
    }

    @JsonValue
    public int id() {
        return id;
    }
}
