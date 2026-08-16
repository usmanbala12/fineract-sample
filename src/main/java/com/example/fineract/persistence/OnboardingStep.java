package com.example.fineract.persistence;

/**
 * The steps of the onboarding saga, in execution order.
 *
 * <p>Each constant maps to exactly one state-changing Fineract command. Ordering
 * is meaningful: a resumed run replays every step strictly after the one
 * recorded on the request, so constants must never be reordered once rows exist.
 */
public enum OnboardingStep {

    PRODUCTS_READY,
    CLIENT_CREATED,
    SAVINGS_OPENED,
    SAVINGS_APPROVED,
    SAVINGS_ACTIVATED,
    SAVINGS_FUNDED,
    LOAN_APPLIED,
    LOAN_APPROVED,
    LOAN_DISBURSED;

    /**
     * Whether this step still needs to run.
     *
     * @param lastCompleted the cursor on the request, or {@code null} if nothing
     *                      has completed yet
     */
    public boolean isPendingAfter(OnboardingStep lastCompleted) {
        return lastCompleted == null || ordinal() > lastCompleted.ordinal();
    }
}
