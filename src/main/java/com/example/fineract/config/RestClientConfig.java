package com.example.fineract.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.RestClient;

import com.example.fineract.client.FineractRetryPolicy;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import java.net.Socket;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.List;

/**
 * Builds a {@link RestClient} pre-configured for Fineract:
 * base URL, HTTP basic auth, the tenant header, and (for local dev) trust of
 * Fineract's self-signed TLS certificate.
 *
 * <p>Uses the JDK's {@link HttpClient} rather than Apache HttpClient so the TLS
 * setup depends only on stable JDK + Spring APIs.
 */
@Configuration
public class RestClientConfig {

    public static final String TENANT_HEADER = "Fineract-Platform-TenantId";

    @Bean
    RestClient fineractRestClient(FineractProperties props) {
        return RestClient.builder()
                .baseUrl(props.baseUrl())
                .requestFactory(requestFactory(props))
                .defaultHeaders(headers -> {
                    headers.setBasicAuth(props.username(), props.password());
                    headers.set(TENANT_HEADER, props.tenant());
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setAccept(List.of(MediaType.APPLICATION_JSON));
                })
                .build();
    }

    /**
     * Retries transient upstream failures with jittered exponential backoff.
     * Safe for commands because each carries a derived {@code Idempotency-Key}
     * that Fineract deduplicates on.
     */
    @Bean
    RetryTemplate fineractRetryTemplate(FineractProperties props) {
        return new RetryTemplate(FineractRetryPolicy.from(props.retry()));
    }

    private ClientHttpRequestFactory requestFactory(FineractProperties props) {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(props.connectTimeout());

        if (props.trustAllCerts()) {
            builder.sslContext(trustAllSslContext());
        }

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(builder.build());
        // Without this a stalled upstream holds the request thread indefinitely:
        // the connect timeout only covers establishing the connection.
        factory.setReadTimeout(props.readTimeout());
        return factory;
    }

    /**
     * An SSLContext that trusts every certificate. Because the no-op trust
     * manager overrides the extended {@code checkServerTrusted} methods, JSSE's
     * hostname/endpoint identification is also skipped -- so this works against a
     * self-signed cert whose CN/SAN doesn't match "localhost".
     *
     * <p><b>DEV ONLY.</b> Never enable {@code fineract.trust-all-certs} outside
     * a local, disposable instance.
     */
    private SSLContext trustAllSslContext() {
        TrustManager trustAll = new X509ExtendedTrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) {
            }

            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{trustAll}, new SecureRandom());
            return sslContext;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to build trust-all SSLContext", e);
        }
    }
}
