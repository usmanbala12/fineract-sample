package com.example.fineract.codes;

/**
 * Payment types are tenant data, not a fixed enumeration — they live in
 * {@code m_payment_type} and an administrator can add more. So this is a named
 * reference to a seeded row rather than an enum.
 *
 * <p>A service that had to work against an arbitrary tenant would look these up
 * through {@code GET /paymenttypes} instead of assuming an id.
 */
public final class PaymentTypeId {

    /** "Money Transfer" — the non-system-defined type every tenant is seeded with. */
    public static final long MONEY_TRANSFER = 1L;

    private PaymentTypeId() {
    }
}
