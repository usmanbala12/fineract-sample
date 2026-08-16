package com.example.fineract.codes;

/**
 * Offices are tenant data. Every Fineract tenant is created with a single
 * root office at id 1, which is the only one this service uses.
 */
public final class OfficeId {

    public static final long HEAD_OFFICE = 1L;

    private OfficeId() {
    }
}
