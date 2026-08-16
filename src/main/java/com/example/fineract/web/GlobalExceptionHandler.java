package com.example.fineract.web;

import com.example.fineract.client.FineractApiException;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.idempotency.UnknownIdempotencyKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps the failure modes callers need to distinguish onto distinct statuses.
 *
 * <p>The idempotency statuses matter as much as the codes: a 409 means "retry
 * later, your original is still running", while a 422 means "this key is
 * already committed to a different payload — pick a new one". Collapsing both
 * into 400 would leave a client unable to tell a safe retry from an unsafe one.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** Surfaces Fineract's own error body, which makes validation problems debuggable. */
    @ExceptionHandler(FineractApiException.class)
    public ProblemDetail handleFineract(FineractApiException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode());
        ProblemDetail problem = ProblemDetail.forStatus(
                status != null ? status : HttpStatus.BAD_GATEWAY);
        problem.setTitle("Fineract API error");
        problem.setDetail(ex.getBody());
        return problem;
    }

    /** The original run holds the key and may still be mid-command. */
    @ExceptionHandler(RequestInFlightException.class)
    public ProblemDetail handleInFlight(RequestInFlightException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Request already in progress");
        problem.setDetail(ex.getMessage());
        return problem;
    }

    /** The key is committed to a different payload; reusing it would be a lie. */
    @ExceptionHandler(IdempotencyConflictException.class)
    public ProblemDetail handleConflict(IdempotencyConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.UNPROCESSABLE_ENTITY);
        problem.setTitle("Idempotency key reused");
        problem.setDetail(ex.getMessage());
        return problem;
    }

    @ExceptionHandler(UnknownIdempotencyKeyException.class)
    public ProblemDetail handleUnknownKey(UnknownIdempotencyKeyException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Unknown idempotency key");
        problem.setDetail(ex.getMessage());
        return problem;
    }

    /** Raised by the {@code IdempotencyKey} value type for a blank or oversized header. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid request");
        problem.setDetail(ex.getMessage());
        return problem;
    }
}
