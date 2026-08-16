package com.example.fineract.idempotency;

/** No request was ever recorded under this idempotency key. */
public class UnknownIdempotencyKeyException extends RuntimeException {

    public UnknownIdempotencyKeyException(IdempotencyKey key) {
        super("No onboarding request found for idempotency key '" + key + "'");
    }
}
