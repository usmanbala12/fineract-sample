package com.example.fineract.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Binds the {@code fineract.*} settings from application.yml.
 *
 * @param baseUrl        full API base, e.g. https://localhost:8443/fineract-provider/api/v1
 * @param tenant         value for the {@code Fineract-Platform-TenantId} header (usually "default")
 * @param username       basic-auth user (default demo user is "mifos")
 * @param password       basic-auth password (default demo password is "password")
 * @param trustAllCerts  trust the self-signed dev certificate — DEV ONLY
 * @param connectTimeout how long to wait for the connection to be established
 * @param readTimeout    how long to wait for a response once connected
 * @param retry          transient-failure retry behaviour
 * @param events         the business-event stream this service consumes
 */
@ConfigurationProperties(prefix = "fineract")
public record FineractProperties(
        String baseUrl,
        String tenant,
        String username,
        String password,
        boolean trustAllCerts,
        Duration connectTimeout,
        Duration readTimeout,
        Retry retry,
        Events events
) {

    /**
     * Fineract's outbound business events.
     *
     * @param enabled whether to consume them at all — off leaves the rest of the
     *                service working, which is what makes the broker optional
     * @param topic   the Kafka topic Fineract publishes to
     * @param groupId this service's consumer group
     */
    public record Events(boolean enabled, String topic, String groupId) {
    }

    /**
     * Exponential backoff for transient upstream failures.
     *
     * @param maxAttempts  total attempts including the first
     * @param initialDelay delay before the second attempt
     * @param multiplier   growth factor applied to each subsequent delay
     * @param maxDelay     ceiling on any single delay
     * @param jitter       random spread, so a fleet retrying together does not
     *                     rebuild the thundering herd it was recovering from
     */
    public record Retry(
            int maxAttempts,
            Duration initialDelay,
            double multiplier,
            Duration maxDelay,
            Duration jitter
    ) {
    }
}
