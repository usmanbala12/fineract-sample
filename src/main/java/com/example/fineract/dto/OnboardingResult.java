package com.example.fineract.dto;

/** IDs of everything created by a full onboarding run. */
public record OnboardingResult(
        Long clientId,
        Long savingsProductId,
        Long savingsAccountId,
        Long loanProductId,
        Long loanId
) {
}
