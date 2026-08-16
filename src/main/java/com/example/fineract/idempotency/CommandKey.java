package com.example.fineract.idempotency;

/**
 * The idempotency key we present to <em>Fineract</em> for a single command.
 *
 * <p>Fineract deduplicates commands carrying the same {@code Idempotency-Key},
 * which is what makes retrying a disbursement safe. For that to hold, the key
 * has to be derived rather than generated: the same logical step must produce
 * the same key on every attempt, in this process or a later one.
 *
 * <p>It is a digest, not the caller's key verbatim — the caller's key is their
 * identifier and has no business being stored in an upstream system.
 */
public record CommandKey(String value) {

    /**
     * Fineract stores this in {@code m_portfolio_command_source.idempotency_key},
     * a {@code varchar(50)}. Exceeding it does not fail validation — it surfaces
     * as a database integrity error partway through the saga.
     */
    public static final int MAX_LENGTH = 50;

    /**
     * Hex characters kept from the digest: 32 is 128 bits, which is far more
     * than enough to keep distinct steps distinct, and fits the column above.
     */
    private static final int DIGEST_LENGTH = 32;

    public CommandKey {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Command key must not be blank");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "Command key must be at most " + MAX_LENGTH + " characters (Fineract limit)");
        }
    }

    /**
     * The key for one step of one caller's request.
     *
     * @param requestedBy the caller that owns the request
     * @param key         the caller's idempotency key
     * @param step        the saga step being executed
     */
    public static CommandKey forStep(String requestedBy, IdempotencyKey key, String step) {
        return digest(PayloadFingerprint.of(requestedBy, key.value(), step));
    }

    /**
     * The key for a global, request-independent resource such as a product.
     * Two callers provisioning the same product must produce the same key.
     */
    public static CommandKey forResource(String type, String name) {
        return digest(PayloadFingerprint.of("resource", type, name));
    }

    private static CommandKey digest(PayloadFingerprint fingerprint) {
        return new CommandKey(fingerprint.value().substring(0, DIGEST_LENGTH));
    }

    @Override
    public String toString() {
        return value;
    }
}
