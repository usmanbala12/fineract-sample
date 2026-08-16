package com.example.fineract.idempotency;

/**
 * The idempotency key was already used for a <em>different</em> payload.
 *
 * <p>Returning the original result would be wrong (the caller asked for
 * something else), and executing the new payload under the same key would
 * defeat the guarantee — so the request is refused.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(IdempotencyKey key) {
        super("Idempotency key '" + key + "' was already used with a different request payload");
    }
}
