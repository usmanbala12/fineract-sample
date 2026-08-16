package com.example.fineract.idempotency;

/**
 * The caller-supplied {@code Idempotency-Key} header, validated once at the edge.
 *
 * <p>A value type rather than a bare {@code String} so it cannot be transposed
 * with the payload fingerprint it travels next to.
 */
public record IdempotencyKey(String value) {

    public static final int MAX_LENGTH = 128;

    public IdempotencyKey {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Idempotency key must not be blank");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "Idempotency key must be at most " + MAX_LENGTH + " characters");
        }
    }

    public static IdempotencyKey of(String value) {
        return new IdempotencyKey(value == null ? null : value.trim());
    }

    @Override
    public String toString() {
        return value;
    }
}
