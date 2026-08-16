package com.example.fineract.idempotency;

/**
 * A request with this key is already running, or was interrupted while running.
 *
 * <p>Deliberately not auto-resumed: an in-flight run may still be mid-command
 * against Fineract, and racing it risks a duplicate disbursement. Callers should
 * retry once the original settles. Rows abandoned by a crash stay visible via
 * the partial index on unfinished requests and are an operator decision.
 */
public class RequestInFlightException extends RuntimeException {

    public RequestInFlightException(IdempotencyKey key) {
        super("A request with idempotency key '" + key + "' is already in progress");
    }
}
