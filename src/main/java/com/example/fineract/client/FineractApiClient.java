package com.example.fineract.client;

import com.example.fineract.dto.CommandResponse;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Thin, reusable wrapper around {@link RestClient} for the Fineract API.
 * Centralises error translation so callers get a {@link FineractApiException}
 * with the server's error body instead of a bare status exception.
 */
@Component
public class FineractApiClient {

    private final RestClient restClient;

    public FineractApiClient(RestClient fineractRestClient) {
        this.restClient = fineractRestClient;
    }

    /** POST a JSON body and parse the standard command envelope. */
    public CommandResponse post(String path, Object body) {
        return restClient.post()
                .uri(path)
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class));
    }

    /**
     * POST a command (approve/activate/disburse/...) expressed as a query param,
     * e.g. {@code command(path, "approve", body)} -> POST {path}?command=approve.
     */
    public CommandResponse command(String path, String command, Object body) {
        return restClient.post()
                .uri(uriBuilder -> uriBuilder.path(path).queryParam("command", command).build())
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class));
    }

    /** PUT a JSON body. */
    public CommandResponse put(String path, Object body) {
        return restClient.put()
                .uri(path)
                .body(body)
                .exchange((request, response) -> handle(response, CommandResponse.class));
    }

    /** GET a single object. */
    public <T> T get(String path, Class<T> type) {
        return restClient.get()
                .uri(path)
                .exchange((request, response) -> handle(response, type));
    }

    /** GET a typed list (used for product look-ups). */
    public <T> List<T> getList(String path, ParameterizedTypeReference<List<T>> type) {
        return restClient.get()
                .uri(path)
                .exchange((request, response) -> handleTyped(response, type));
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
