package com.example.fineract.idempotency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 of the request payload, stored beside the idempotency key.
 *
 * <p>Without it, a client that reused a key with a different body would silently
 * receive the first request's result. With it, the reuse is refused outright.
 */
public record PayloadFingerprint(String value) {

    private static final int HEX_LENGTH = 64;

    /**
     * ASCII unit separator (0x1F). Joining on a character that cannot occur in
     * the fields keeps the canonical form unambiguous, so {@code ("ab", "c")}
     * and {@code ("a", "bc")} cannot collide.
     */
    private static final String SEPARATOR = String.valueOf((char) 0x1F);

    public PayloadFingerprint {
        if (value == null || value.length() != HEX_LENGTH) {
            throw new IllegalArgumentException(
                    "Fingerprint must be a " + HEX_LENGTH + "-character SHA-256 hex digest");
        }
    }

    /** Fingerprint the given fields, in order. */
    public static PayloadFingerprint of(String... parts) {
        return new PayloadFingerprint(sha256Hex(String.join(SEPARATOR, parts)));
    }

    private static String sha256Hex(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // Every JVM is required to ship SHA-256; unreachable in practice.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
