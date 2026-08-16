package com.example.fineract.web;

import com.example.fineract.client.FineractApiException;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.RequestInFlightException;
import com.example.fineract.idempotency.UnknownIdempotencyKeyException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.UUID;

/**
 * Maps the failure modes callers need to distinguish onto distinct statuses.
 *
 * <p>The idempotency statuses matter as much as the codes: a 409 means "retry
 * later, your original is still running", while a 422 means "this key is
 * already committed to a different payload — pick a new one". Collapsing both
 * into 400 would leave a client unable to tell a safe retry from an unsafe one.
 *
 * <p>Extends {@link ResponseEntityExceptionHandler} so Spring's own request
 * exceptions — a missing header, a failed {@code @Valid} — keep their 400s.
 * Without it the catch-all below outranks them and every malformed request
 * becomes a 500.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Upstream failures are reported as a bad gateway with a reference, never by
     * forwarding Fineract's response.
     *
     * <p>That body names internal parameters, validation codes and platform
     * versions — useful in a log, an information-disclosure finding in a
     * response. The reference ties the caller's report to the log line; the same
     * detail is also on the request row, retrievable by idempotency key.
     */
    @ExceptionHandler(FineractApiException.class)
    public ProblemDetail handleFineract(FineractApiException ex) {
        String reference = UUID.randomUUID().toString();
        log.warn("Fineract call failed [ref={}] status={} body={}",
                reference, ex.getStatusCode(), ex.getBody());

        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_GATEWAY);
        problem.setTitle("Core banking platform error");
        problem.setDetail("The core banking platform rejected the request. "
                + "Quote reference " + reference + " when reporting this.");
        problem.setProperty("reference", reference);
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

    /** Anything unanticipated: log it, tell the caller nothing about our internals. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        String reference = UUID.randomUUID().toString();
        log.error("Unhandled exception [ref={}]", reference, ex);

        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        problem.setTitle("Internal error");
        problem.setDetail("Something went wrong. Quote reference " + reference
                + " when reporting this.");
        problem.setProperty("reference", reference);
        return problem;
    }
}
