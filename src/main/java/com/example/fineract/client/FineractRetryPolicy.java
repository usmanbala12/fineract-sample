package com.example.fineract.client;

import com.example.fineract.config.FineractProperties;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.web.client.ResourceAccessException;

/**
 * Which upstream failures are worth trying again.
 *
 * <p>The distinction that matters is transient versus decided. A timeout or a
 * 503 means Fineract never formed an opinion, so another attempt may succeed. A
 * 400 means it looked at the request and rejected it; retrying sends the same
 * bad request again, more slowly.
 *
 * <p>Retrying commands is only safe because every state-changing call carries a
 * derived {@code Idempotency-Key} that Fineract deduplicates on — see
 * {@link com.example.fineract.idempotency.CommandKey}.
 */
public final class FineractRetryPolicy {

    /** Too Many Requests: upstream is asking us to back off, not refusing outright. */
    private static final int TOO_MANY_REQUESTS = 429;

    private FineractRetryPolicy() {
    }

    public static RetryPolicy from(FineractProperties.Retry retry) {
        return RetryPolicy.builder()
                // maxRetries counts attempts *after* the first.
                .maxRetries(Math.max(0, retry.maxAttempts() - 1))
                .delay(retry.initialDelay())
                .multiplier(retry.multiplier())
                .maxDelay(retry.maxDelay())
                .jitter(retry.jitter())
                .predicate(FineractRetryPolicy::isTransient)
                .build();
    }

    /** True if {@code failure} might resolve itself on another attempt. */
    public static boolean isTransient(Throwable failure) {
        if (failure instanceof ResourceAccessException) {
            // Connect or read timeout, connection reset, DNS blip — no response.
            return true;
        }
        if (failure instanceof FineractApiException api) {
            return api.getStatusCode() >= 500 || api.getStatusCode() == TOO_MANY_REQUESTS;
        }
        return false;
    }
}
