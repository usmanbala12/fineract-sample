package com.example.fineract.persistence;

import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.idempotency.RequestInFlightException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * An in-memory stand-in for {@link OnboardingRequestStore}, mirroring its claim
 * decisions and cursor updates.
 *
 * <p>It lives in this package so it can drive the entity's package-private state
 * transitions, exactly as the real store does. Saga behaviour is asserted
 * against this; the real store's SQL, locking and constraints are covered by
 * {@code OnboardingRequestStoreIntegrationTest} against a real PostgreSQL.
 */
public class InMemoryOnboardingRequestStore extends OnboardingRequestStore {

    private final Map<Long, OnboardingRequest> byId = new LinkedHashMap<>();
    /** Keyed by caller and key together, mirroring the composite unique constraint. */
    private final Map<String, Long> idsByCallerAndKey = new HashMap<>();
    private long nextId = 1L;

    public InMemoryOnboardingRequestStore() {
        super(null);
    }

    @Override
    public OnboardingRequest claim(IdempotencyKey key,
                                   String requestedBy,
                                   PayloadFingerprint fingerprint,
                                   OnboardingRequestType type,
                                   String firstname,
                                   String lastname) {
        Long existingId = idsByCallerAndKey.get(scoped(key, requestedBy));
        if (existingId != null) {
            OnboardingRequest request = byId.get(existingId);
            if (!request.matchesPayload(fingerprint.value())) {
                throw new IdempotencyConflictException(key);
            }
            if (request.isCompleted()) {
                return request;
            }
            if (request.isInProgress()) {
                throw new RequestInFlightException(key);
            }
            request.reopen();
            return request;
        }

        OnboardingRequest request = OnboardingRequest.claim(
                key.value(), requestedBy, fingerprint.value(), type, firstname, lastname);
        long id = nextId++;
        ReflectionTestUtils.setField(request, "id", id);
        byId.put(id, request);
        idsByCallerAndKey.put(scoped(key, requestedBy), id);
        return request;
    }

    private static String scoped(IdempotencyKey key, String requestedBy) {
        return requestedBy + "\u001f" + key.value();
    }

    @Override
    public OnboardingRequest recordProducts(long id, Long savingsProductId, Long loanProductId) {
        OnboardingRequest request = require(id);
        request.recordProducts(savingsProductId, loanProductId);
        return request;
    }

    @Override
    public OnboardingRequest recordClient(long id, Long clientId) {
        OnboardingRequest request = require(id);
        request.recordClient(clientId);
        return request;
    }

    @Override
    public OnboardingRequest recordSavingsAccount(long id, Long savingsAccountId) {
        OnboardingRequest request = require(id);
        request.recordSavingsAccount(savingsAccountId);
        return request;
    }

    @Override
    public OnboardingRequest recordDeposit(long id, BigDecimal amount) {
        OnboardingRequest request = require(id);
        request.recordDeposit(amount);
        return request;
    }

    @Override
    public OnboardingRequest recordLoan(long id, Long loanId) {
        OnboardingRequest request = require(id);
        request.recordLoan(loanId);
        return request;
    }

    @Override
    public OnboardingRequest advance(long id, OnboardingStep step) {
        OnboardingRequest request = require(id);
        request.advanceTo(step);
        return request;
    }

    @Override
    public OnboardingRequest complete(long id) {
        OnboardingRequest request = require(id);
        request.complete();
        return request;
    }

    @Override
    public OnboardingRequest fail(long id, OnboardingStep step, String detail) {
        OnboardingRequest request = require(id);
        request.fail(step, detail);
        return request;
    }

    @Override
    public Optional<OnboardingRequest> findByKey(IdempotencyKey key, String requestedBy) {
        return Optional.ofNullable(idsByCallerAndKey.get(scoped(key, requestedBy))).map(byId::get);
    }

    @Override
    public List<OnboardingRequest> findUnfinished() {
        List<OnboardingRequest> unfinished = new ArrayList<>();
        byId.values().stream().filter(OnboardingRequest::isInProgress).forEach(unfinished::add);
        return unfinished;
    }

    private OnboardingRequest require(long id) {
        OnboardingRequest request = byId.get(id);
        if (request == null) {
            throw new IllegalStateException("Onboarding request " + id + " disappeared mid-run");
        }
        return request;
    }
}
