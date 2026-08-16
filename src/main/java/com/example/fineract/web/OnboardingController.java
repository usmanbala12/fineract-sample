package com.example.fineract.web;

import com.example.fineract.dto.EventSummary;
import com.example.fineract.dto.OnboardingResult;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.service.OnboardingService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Onboarding endpoints.
 *
 * <pre>
 *   POST /api/onboarding/run        products -> client -> funded savings -> disbursed loan
 *   POST /api/clients               just the client
 *   GET  /api/onboarding/{key}      state of an earlier request
 *   GET  /api/onboarding/{key}/events   what Fineract reports it actually did
 * </pre>
 *
 * <p>Both writes require an {@code Idempotency-Key} header. It is not optional:
 * these endpoints open accounts and disburse loans, and a caller that retries
 * after a timeout must be able to do so without creating a second one.
 *
 * <p>All three require a JWT bearer token. The token's subject owns the
 * idempotency keys it uses, so two callers can pick the same key string without
 * colliding — and without either seeing the other's requests.
 */
@RestController
@RequestMapping("/api")
public class OnboardingController {

    public static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

    private final OnboardingService onboarding;

    public OnboardingController(OnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    /**
     * A name to onboard.
     *
     * <p>Blank names are rejected rather than defaulted: this payload is
     * persisted, fingerprinted and used to open real accounts, so inventing a
     * customer for an empty request would be the wrong kind of helpful.
     */
    public record NameRequest(
            @NotBlank(message = "firstname is required")
            @Size(max = 100, message = "firstname must be at most 100 characters")
            String firstname,

            @NotBlank(message = "lastname is required")
            @Size(max = 100, message = "lastname must be at most 100 characters")
            String lastname
    ) {
    }

    @PostMapping("/onboarding/run")
    public OnboardingResult run(@RequestHeader(IDEMPOTENCY_HEADER) String idempotencyKey,
                                @Valid @RequestBody NameRequest body,
                                @AuthenticationPrincipal Jwt caller) {
        return onboarding.run(IdempotencyKey.of(idempotencyKey), caller.getSubject(),
                body.firstname(), body.lastname());
    }

    @PostMapping("/clients")
    public OnboardingResult createClient(@RequestHeader(IDEMPOTENCY_HEADER) String idempotencyKey,
                                         @Valid @RequestBody NameRequest body,
                                         @AuthenticationPrincipal Jwt caller) {
        return onboarding.createClient(IdempotencyKey.of(idempotencyKey), caller.getSubject(),
                body.firstname(), body.lastname());
    }

    /**
     * Look up what happened to an earlier request. Lets a caller that lost the
     * response recover it without re-POSTing.
     */
    @GetMapping("/onboarding/{idempotencyKey}")
    public OnboardingResult lookup(@PathVariable String idempotencyKey,
                                   @AuthenticationPrincipal Jwt caller) {
        return onboarding.lookup(IdempotencyKey.of(idempotencyKey), caller.getSubject());
    }

    /**
     * The business events Fineract raised for everything this request created —
     * including changes made in Fineract directly, which our own records cannot
     * know about.
     */
    @GetMapping("/onboarding/{idempotencyKey}/events")
    public List<EventSummary> events(@PathVariable String idempotencyKey,
                                     @AuthenticationPrincipal Jwt caller) {
        return onboarding.eventsFor(IdempotencyKey.of(idempotencyKey), caller.getSubject());
    }
}
