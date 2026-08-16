package com.example.fineract.persistence;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OnboardingStepTest {

    @Test
    void everyStepIsPendingWhenNothingHasCompleted() {
        for (OnboardingStep step : OnboardingStep.values()) {
            assertThat(step.isPendingAfter(null))
                    .as("%s pending on a fresh request", step)
                    .isTrue();
        }
    }

    @Test
    void stepsUpToAndIncludingTheCursorAreNotPending() {
        OnboardingStep cursor = OnboardingStep.SAVINGS_ACTIVATED;

        assertThat(OnboardingStep.PRODUCTS_READY.isPendingAfter(cursor)).isFalse();
        assertThat(OnboardingStep.CLIENT_CREATED.isPendingAfter(cursor)).isFalse();
        assertThat(OnboardingStep.SAVINGS_ACTIVATED.isPendingAfter(cursor)).isFalse();
    }

    @Test
    void stepsAfterTheCursorArePending() {
        OnboardingStep cursor = OnboardingStep.SAVINGS_ACTIVATED;

        assertThat(OnboardingStep.SAVINGS_FUNDED.isPendingAfter(cursor)).isTrue();
        assertThat(OnboardingStep.LOAN_APPLIED.isPendingAfter(cursor)).isTrue();
        assertThat(OnboardingStep.LOAN_DISBURSED.isPendingAfter(cursor)).isTrue();
    }

    /**
     * The cursor is persisted by name but compared by ordinal, so the declared
     * order is part of the schema contract. Reordering would silently re-run or
     * skip steps on requests already in the database.
     */
    @Test
    void declaredOrderMatchesTheExecutionOrder() {
        assertThat(OnboardingStep.values()).containsExactly(
                OnboardingStep.PRODUCTS_READY,
                OnboardingStep.CLIENT_CREATED,
                OnboardingStep.SAVINGS_OPENED,
                OnboardingStep.SAVINGS_APPROVED,
                OnboardingStep.SAVINGS_ACTIVATED,
                OnboardingStep.SAVINGS_FUNDED,
                OnboardingStep.LOAN_APPLIED,
                OnboardingStep.LOAN_APPROVED,
                OnboardingStep.LOAN_DISBURSED);
    }
}
