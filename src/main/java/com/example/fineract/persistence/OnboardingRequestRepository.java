package com.example.fineract.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OnboardingRequestRepository extends JpaRepository<OnboardingRequest, Long> {

    Optional<OnboardingRequest> findByRequestedByAndIdempotencyKey(String requestedBy,
                                                                   String idempotencyKey);

    /**
     * Load for claiming, taking a row lock so two concurrent retries of the same
     * key serialise here rather than both deciding to resume the saga.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select r from OnboardingRequest r
            where r.requestedBy = :requestedBy and r.idempotencyKey = :idempotencyKey
            """)
    Optional<OnboardingRequest> findForUpdate(@Param("requestedBy") String requestedBy,
                                              @Param("idempotencyKey") String idempotencyKey);

    /**
     * Runs that never reached a terminal state — the operational queue.
     * Served by {@code idx_onboarding_request_unfinished}.
     */
    List<OnboardingRequest> findByStatusOrderByUpdatedAtAsc(OnboardingStatus status);

    Optional<OnboardingRequest> findByClientId(Long clientId);
}
