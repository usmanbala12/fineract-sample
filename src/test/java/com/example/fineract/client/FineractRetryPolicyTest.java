package com.example.fineract.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;

import java.net.SocketTimeoutException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which failures are retried. The distinction is transient versus decided: a
 * timeout means Fineract never formed an opinion, a 400 means it did.
 */
class FineractRetryPolicyTest {

    @Test
    void retriesWhenNoResponseArrived() {
        assertThat(FineractRetryPolicy.isTransient(
                new ResourceAccessException("read timed out", new SocketTimeoutException())))
                .isTrue();
    }

    @Test
    void retriesServerErrorsAndBackpressure() {
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.INTERNAL_SERVER_ERROR, "{}"))).isTrue();
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.SERVICE_UNAVAILABLE, "{}"))).isTrue();
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.TOO_MANY_REQUESTS, "{}"))).isTrue();
    }

    /** Resending a request Fineract already rejected just fails again, slower. */
    @Test
    void doesNotRetryARequestThatWasRejectedOnItsMerits() {
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.BAD_REQUEST, "validation failed"))).isFalse();
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.UNAUTHORIZED, "{}"))).isFalse();
        assertThat(FineractRetryPolicy.isTransient(
                new FineractApiException(HttpStatus.NOT_FOUND, "{}"))).isFalse();
    }

    @Test
    void doesNotRetryUnrelatedFailures() {
        assertThat(FineractRetryPolicy.isTransient(new IllegalStateException("bug"))).isFalse();
    }
}
