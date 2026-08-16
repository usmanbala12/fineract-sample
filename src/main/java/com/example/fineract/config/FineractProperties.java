package com.example.fineract.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code fineract.*} settings from application.yml.
 *
 * @param baseUrl       full API base, e.g. https://localhost:8443/fineract-provider/api/v1
 * @param tenant        value for the {@code Fineract-Platform-TenantId} header (usually "default")
 * @param username      basic-auth user (default demo user is "mifos")
 * @param password      basic-auth password (default demo password is "password")
 * @param trustAllCerts trust the self-signed dev certificate — DEV ONLY
 */
@ConfigurationProperties(prefix = "fineract")
public record FineractProperties(
        String baseUrl,
        String tenant,
        String username,
        String password,
        boolean trustAllCerts
) {
}
