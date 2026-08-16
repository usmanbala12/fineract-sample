package com.example.fineract.client;

import com.example.fineract.dto.CommandResponse;
import com.example.fineract.idempotency.CommandKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;

/**
 * Thin, reusable wrapper around {@link RestClient} for the Fineract API.
 *
 * <p>Centralises three things every caller would otherwise repeat: error
 * translation into {@link FineractApiException}, retry of transient failures,
 * and the {@code Idempotency-Key} header that makes those retries safe.
 *
 * <p>Every state-changing method demands a {@link CommandKey}. That is
 * deliberate — a signature that let you omit it would eventually be used to
 * retry a disbursement without one.
 */
@Component
public class FineractApiClient {

    private static final Logger log = LoggerFactory.getLogger(FineractApiClient.class);

    /** Fineract deduplicates commands presenting a key it has already executed. */
    static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final RestClient restClient;
    private final RetryTemplate retryTemplate;

    public FineractApiClient(RestClient fineractRestClient, RetryTemplate fineractRetryTemplate) {
        this.restClient = fineractRestClient;
        this.retryTemplate = fineractRetryTemplate;
    }

    /** POST a JSON body and parse the standard command envelope. */
    public CommandResponse post(String path, Object body, CommandKey key) {
        return withRetry(() -> restClient.post()
                .uri(path)
                .header(IDEMPOTENCY_HEADER, key.value())
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class)));
    }

    /**
     * POST a command (approve/activate/disburse/...) expressed as a query param,
     * e.g. {@code command(path, "approve", body, key)} -> POST {path}?command=approve.
     */
    public CommandResponse command(String path, String command, Object body, CommandKey key) {
        return withRetry(() -> restClient.post()
                .uri(uriBuilder -> uriBuilder.path(path).queryParam("command", command).build())
                .header(IDEMPOTENCY_HEADER, key.value())
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class)));
    }

    /** PUT a JSON body. */
    public CommandResponse put(String path, Object body, CommandKey key) {
        return withRetry(() -> restClient.put()
                .uri(path)
                .header(IDEMPOTENCY_HEADER, key.value())
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class)));
    }

    /** GET a single object. */
    public <T> T get(String path, Class<T> type) {
        return withRetry(() -> restClient.get()
                .uri(path)
                .exchange((request, response) -> handle(response, type)));
    }

    /** GET a typed list (used for product look-ups). */
    public <T> List<T> getList(String path, ParameterizedTypeReference<List<T>> type) {
        return withRetry(() -> restClient.get()
                .uri(path)
                .exchange((request, response) -> handleTyped(response, type)));
    }

    /**
     * Run {@code call}, retrying transient failures.
     *
     * <p>When the attempts run out the original exception is rethrown, not the
     * retry wrapper: callers up the stack — the saga's failure recorder, the
     * exception handler — are written against {@link FineractApiException} and
     * should not have to unwrap anything to see it.
     */
    private <T> T withRetry(Supplier<T> call) {
        try {
            return retryTemplate.execute(call::get);
        } catch (RetryException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                log.warn("Fineract call failed after retries: {}", runtime.toString());
                throw runtime;
            }
            throw new IllegalStateException("Fineract call failed after retries", cause);
        }
    }

    private <T> T handle(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response,
                         Class<T> type) throws java.io.IOException {
        throwIfError(response);
        return response.bodyTo(type);
    }

    private <T> T handleTyped(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response,
                              ParameterizedTypeReference<T> type) throws java.io.IOException {
        throwIfError(response);
        return response.bodyTo(type);
    }

    private void throwIfError(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response)
            throws java.io.IOException {
        if (response.getStatusCode().isError()) {
            String body = new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8);
            throw new FineractApiException(response.getStatusCode(), body);
        }
    }
}
