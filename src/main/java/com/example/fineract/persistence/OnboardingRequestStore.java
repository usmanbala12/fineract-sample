package com.example.fineract.persistence;

import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.idempotency.RequestInFlightException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * The only way the onboarding flow touches its database.
 *
 * <p>Two rules shape this class:
 *
 * <ol>
 *   <li><b>No transaction spans a Fineract call.</b> The orchestrator is
 *       deliberately non-transactional; each method here opens and commits its
 *       own short transaction. Holding a database transaction open across a
 *       remote HTTP call would pin a connection for the duration of the call and
 *       roll back confirmed progress on a later failure.</li>
 *   <li><b>Progress is durable the moment Fineract confirms it.</b> Every step
 *       recorder is {@code REQUIRES_NEW}, so a committed step survives even if
 *       the caller is later wrapped in a transaction that rolls back.</li>
 * </ol>
 */
@Service
public class OnboardingRequestStore {

    private static final Logger log = LoggerFactory.getLogger(OnboardingRequestStore.class);

    private final OnboardingRequestRepository repository;

    public OnboardingRequestStore(OnboardingRequestRepository repository) {
        this.repository = repository;
    }

    /**
     * Take ownership of an idempotency key, deciding what should happen next.
     *
     * @return a request to execute; if it is {@link OnboardingRequest#isCompleted()}
     *         the caller must replay the stored result and run nothing
     * <p>The key is scoped to {@code requestedBy}: two callers may use the same
     * key string without seeing each other's requests.
     *
     * @throws IdempotencyConflictException if the key was used with a different payload
     * @throws RequestInFlightException     if another run holds the key
     */
    @Transactional
    public OnboardingRequest claim(IdempotencyKey key,
                                   String requestedBy,
                                   PayloadFingerprint fingerprint,
                                   OnboardingRequestType type,
                                   String firstname,
                                   String lastname) {

        var existing = repository.findForUpdate(requestedBy, key.value());
        if (existing.isPresent()) {
            OnboardingRequest request = existing.get();

            if (!request.matchesPayload(fingerprint.value())) {
                throw new IdempotencyConflictException(key);
            }
            if (request.isCompleted()) {
                log.info("Replaying completed request id={} for key '{}'", request.getId(), key);
                return request;
            }
            if (request.isInProgress()) {
                throw new RequestInFlightException(key);
            }

            request.reopen();
            log.info("Resuming failed request id={} for key '{}' from step {} (attempt {})",
                    request.getId(), key, request.getLastCompletedStep(), request.getAttempts());
            return request;
        }

        try {
            OnboardingRequest request = repository.saveAndFlush(OnboardingRequest.claim(
                    key.value(), requestedBy, fingerprint.value(), type, firstname, lastname));
            log.info("Claimed request id={} for key '{}'", request.getId(), key);
            return request;
        } catch (DataIntegrityViolationException e) {
            // Lost the insert race: a concurrent duplicate inserted the same key
            // between our lookup and our insert. The unique constraint, not this
            // code, is what guarantees only one of them proceeds.
            throw new RequestInFlightException(key);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest recordProducts(long id, Long savingsProductId, Long loanProductId) {
        OnboardingRequest request = require(id);
        request.recordProducts(savingsProductId, loanProductId);
        return request;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest recordClient(long id, Long clientId) {
        OnboardingRequest request = require(id);
        request.recordClient(clientId);
        return request;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest recordSavingsAccount(long id, Long savingsAccountId) {
        OnboardingRequest request = require(id);
        request.recordSavingsAccount(savingsAccountId);
        return request;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest recordDeposit(long id, BigDecimal amount) {
        OnboardingRequest request = require(id);
        request.recordDeposit(amount);
        return request;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest recordLoan(long id, Long loanId) {
        OnboardingRequest request = require(id);
        request.recordLoan(loanId);
        return request;
    }

    /** Advance the cursor past a step that yields no new identifier. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest advance(long id, OnboardingStep step) {
        OnboardingRequest request = require(id);
        request.advanceTo(step);
        return request;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest complete(long id) {
        OnboardingRequest request = require(id);
        request.complete();
        log.info("Request id={} completed after {} attempt(s)", id, request.getAttempts());
        return request;
    }

    /**
     * Record a failure. {@code REQUIRES_NEW} matters most here: the failure must
     * be committed even though the caller is about to propagate the exception.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OnboardingRequest fail(long id, OnboardingStep step, String detail) {
        OnboardingRequest request = require(id);
        request.fail(step, truncate(detail));
        log.warn("Request id={} failed at step {}", id, step);
        return request;
    }

    @Transactional(readOnly = true)
    public Optional<OnboardingRequest> findByKey(IdempotencyKey key, String requestedBy) {
        return repository.findByRequestedByAndIdempotencyKey(requestedBy, key.value());
    }

    @Transactional(readOnly = true)
    public List<OnboardingRequest> findUnfinished() {
        return repository.findByStatusOrderByUpdatedAtAsc(OnboardingStatus.IN_PROGRESS);
    }

    private OnboardingRequest require(long id) {
        return repository.findById(id).orElseThrow(() ->
                new IllegalStateException("Onboarding request " + id + " disappeared mid-run"));
    }

    /** Upstream error bodies can be long; the column is TEXT but rows stay readable. */
    private static String truncate(String detail) {
        if (detail == null) {
            return null;
        }
        return detail.length() <= 2000 ? detail : detail.substring(0, 2000) + "...";
    }
}
