package com.example.fineract.client;

import org.springframework.http.HttpStatusCode;

/** Raised when Fineract returns a non-2xx response; carries the raw error body. */
public class FineractApiException extends RuntimeException {

    private final int statusCode;
    private final String body;

    public FineractApiException(HttpStatusCode status, String body) {
        super("Fineract API error " + status.value() + ": " + body);
        this.statusCode = status.value();
        this.body = body;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getBody() {
        return body;
    }
}
