package com.example.fineract.persistence;

import com.example.fineract.TestcontainersConfiguration;
import com.example.fineract.idempotency.IdempotencyConflictException;
import com.example.fineract.idempotency.IdempotencyKey;
import com.example.fineract.idempotency.PayloadFingerprint;
import com.example.fineract.idempotency.RequestInFlightException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The store against a real PostgreSQL with the real Flyway migration.
 *
 * <p>Notably <em>not</em> {@code @Transactional}: the store commits after each
 * step on purpose, and a surrounding rollback would hide exactly the behaviour
 * under test.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("dev")
class OnboardingRequestStoreIntegrationTest {

    @Autowired
    private OnboardingRequestStore store;

    @Autowired
    private OnboardingRequestRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String FIRST = "Ada";
    private static final String LAST = "Lovelace";
    private static final String CALLER = "partner-a";
    private static final String OTHER_CALLER = "partner-b";

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private static IdempotencyKey key(String suffix) {
        return IdempotencyKey.of("it-" + suffix);
    }

    private static PayloadFingerprint fingerprint(String firstname, String lastname) {
        return PayloadFingerprint.of(
                OnboardingRequestType.FULL_ONBOARDING.name(), firstname, lastname);
    }

    private OnboardingRequest claimFresh(IdempotencyKey k) {
        return claimFresh(k, CALLER);
    }

    private OnboardingRequest claimFresh(IdempotencyKey k, String requestedBy) {
        return store.claim(k, requestedBy, fingerprint(FIRST, LAST),
                OnboardingRequestType.FULL_ONBOARDING, FIRST, LAST);
    }

    @Test
    void claimingAnUnseenKeyInsertsAnInProgressRequest() {
        OnboardingRequest request = claimFresh(key("fresh"));

        assertThat(request.getId()).isNotNull();
        assertThat(request.getStatus()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(request.getLastCompletedStep()).isNull();
        assertThat(request.getAttempts()).isEqualTo(1);
        assertThat(request.getCreatedAt()).isNotNull();
    }

    @Test
    void claimingAnInFlightKeyIsRefused() {
        IdempotencyKey k = key("inflight");
        claimFresh(k);

        assertThatThrownBy(() -> claimFresh(k)).isInstanceOf(RequestInFlightException.class);
    }

    @Test
    void claimingACompletedKeyReturnsTheStoredResultForReplay() {
        IdempotencyKey k = key("completed");
        long id = claimFresh(k).getId();
        store.recordClient(id, 33L);
        store.complete(id);

        OnboardingRequest replay = claimFresh(k);

        assertThat(replay.isCompleted()).isTrue();
        assertThat(replay.getClientId()).isEqualTo(33L);
        assertThat(replay.getCompletedAt()).isNotNull();
        assertThat(replay.getAttempts()).isEqualTo(1);
    }

    @Test
    void claimingAKeyWithADifferentPayloadIsRefused() {
        IdempotencyKey k = key("mismatch");
        claimFresh(k);

        assertThatThrownBy(() -> store.claim(k, CALLER, fingerprint("Grace", "Hopper"),
                OnboardingRequestType.FULL_ONBOARDING, "Grace", "Hopper"))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void claimingAFailedKeyReopensItPreservingTheCursor() {
        IdempotencyKey k = key("failed");
        long id = claimFresh(k).getId();
        store.recordProducts(id, 11L, 22L);
        store.recordClient(id, 33L);
        store.fail(id, OnboardingStep.SAVINGS_OPENED, "savings blew up");

        OnboardingRequest reopened = claimFresh(k);

        assertThat(reopened.getStatus()).isEqualTo(OnboardingStatus.IN_PROGRESS);
        assertThat(reopened.getAttempts()).isEqualTo(2);
        assertThat(reopened.getFailedStep()).isNull();
        assertThat(reopened.getFailureDetail()).isNull();
        // The point of reopening: the work already confirmed by Fineract survives.
        assertThat(reopened.getLastCompletedStep()).isEqualTo(OnboardingStep.CLIENT_CREATED);
        assertThat(reopened.getClientId()).isEqualTo(33L);
        assertThat(reopened.getSavingsProductId()).isEqualTo(11L);
    }

    @Test
    void eachRecordedStepIsCommittedIndependently() {
        long id = claimFresh(key("steps")).getId();

        store.recordProducts(id, 11L, 22L);
        store.recordClient(id, 33L);
        store.recordSavingsAccount(id, 44L);
        store.advance(id, OnboardingStep.SAVINGS_APPROVED);
        store.advance(id, OnboardingStep.SAVINGS_ACTIVATED);
        store.recordDeposit(id, new BigDecimal("500"));
        store.recordLoan(id, 55L);

        // Read back through a fresh query, not the returned instance.
        OnboardingRequest persisted = repository.findById(id).orElseThrow();
        assertThat(persisted.getLastCompletedStep()).isEqualTo(OnboardingStep.LOAN_APPLIED);
        assertThat(persisted.getSavingsAccountId()).isEqualTo(44L);
        assertThat(persisted.getDepositAmount()).isEqualByComparingTo("500");
        assertThat(persisted.getLoanId()).isEqualTo(55L);
    }

    /**
     * The idempotency guarantee rests on this constraint, not on application
     * logic — two concurrent claims that both miss the lookup must not both insert.
     */
    @Test
    void theDatabaseRejectsADuplicateIdempotencyKey() {
        IdempotencyKey k = key("duplicate");
        claimFresh(k);

        assertThatThrownBy(() -> repository.saveAndFlush(OnboardingRequest.claim(
                k.value(), CALLER, fingerprint(FIRST, LAST).value(),
                OnboardingRequestType.FULL_ONBOARDING, FIRST, LAST)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** A COMPLETED row must carry a completion timestamp; the schema enforces it. */
    @Test
    void theDatabaseRejectsACompletedRowWithoutACompletionTimestamp() {
        long id = claimFresh(key("checkconstraint")).getId();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "update onboarding_request set status = 'COMPLETED' where id = ?", id))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unfinishedRequestsAreQueryable() {
        long open = claimFresh(key("open")).getId();
        long done = claimFresh(key("done")).getId();
        store.complete(done);

        assertThat(store.findUnfinished())
                .extracting(OnboardingRequest::getId)
                .containsExactly(open);
    }

    /**
     * The composite unique constraint, exercised: the same key string from two
     * different callers must produce two independent requests, not a collision
     * and not a replay of someone else's result.
     */
    @Test
    void thesameKeyFromTwoCallersYieldsTwoIndependentRequests() {
        IdempotencyKey shared = key("shared");

        OnboardingRequest mine = claimFresh(shared, CALLER);
        OnboardingRequest theirs = claimFresh(shared, OTHER_CALLER);

        assertThat(theirs.getId()).isNotEqualTo(mine.getId());
        assertThat(mine.getRequestedBy()).isEqualTo(CALLER);
        assertThat(theirs.getRequestedBy()).isEqualTo(OTHER_CALLER);
    }

    @Test
    void aCompletedRequestIsInvisibleToAnotherCaller() {
        IdempotencyKey shared = key("invisible");
        long id = claimFresh(shared, CALLER).getId();
        store.recordClient(id, 77L);
        store.complete(id);

        assertThat(store.findByKey(shared, CALLER)).isPresent();
        assertThat(store.findByKey(shared, OTHER_CALLER)).isEmpty();
    }

    @Test
    void findsTheRequestThatCreatedAGivenClient() {
        long id = claimFresh(key("byclient")).getId();
        store.recordClient(id, 99L);

        assertThat(repository.findByClientId(99L)).hasValueSatisfying(
                request -> assertThat(request.getId()).isEqualTo(id));
    }
}
