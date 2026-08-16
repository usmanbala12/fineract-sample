package com.example.fineract.dto;

import com.example.fineract.persistence.OnboardingRequest;
import com.example.fineract.persistence.OnboardingStatus;
import com.example.fineract.persistence.OnboardingStep;

import java.math.BigDecimal;

/**
 * What an onboarding run produced.
 *
 * <p>{@code replayed} tells the caller this response came from the stored record
 * of an earlier identical request rather than from fresh work — the visible half
 * of the idempotency guarantee.
 */
public record OnboardingResult(
        String idempotencyKey,
        String requestedBy,
        OnboardingStatus status,
        OnboardingStep lastCompletedStep,
        boolean replayed,
        int attempts,
        Long clientId,
        Long savingsProductId,
        Long savingsAccountId,
        BigDecimal depositAmount,
        Long loanProductId,
        Long loanId
) {

    public static OnboardingResult of(OnboardingRequest request, boolean replayed) {
        return new OnboardingResult(
                request.getIdempotencyKey(),
                request.getRequestedBy(),
                request.getStatus(),
                request.getLastCompletedStep(),
                replayed,
                request.getAttempts(),
                request.getClientId(),
                request.getSavingsProductId(),
                request.getSavingsAccountId(),
                request.getDepositAmount(),
                request.getLoanProductId(),
                request.getLoanId());
    }
}
