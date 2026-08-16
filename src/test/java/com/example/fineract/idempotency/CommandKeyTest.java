package com.example.fineract.idempotency;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommandKeyTest {

    private static final IdempotencyKey KEY = IdempotencyKey.of("run-0001");

    /** Retrying a step only stays safe if the key it presents is reproducible. */
    @Test
    void isStableForTheSameCallerKeyAndStep() {
        assertThat(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED"))
                .isEqualTo(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED"));
    }

    @Test
    void differsPerStep() {
        assertThat(CommandKey.forStep("partner-a", KEY, "LOAN_APPROVED"))
                .isNotEqualTo(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED"));
    }

    @Test
    void differsPerCaller() {
        assertThat(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED"))
                .isNotEqualTo(CommandKey.forStep("partner-b", KEY, "LOAN_DISBURSED"));
    }

    @Test
    void differsPerCallerKey() {
        assertThat(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED"))
                .isNotEqualTo(CommandKey.forStep("partner-a", IdempotencyKey.of("run-0002"), "LOAN_DISBURSED"));
    }

    /** The caller's key is their identifier; it has no business reaching Fineract verbatim. */
    @Test
    void doesNotExposeTheCallersKey() {
        assertThat(CommandKey.forStep("partner-a", KEY, "LOAN_DISBURSED").value())
                .doesNotContain("run-0001")
                .doesNotContain("partner-a")
                .matches("[0-9a-f]+");
    }

    /**
     * Fineract stores this in a varchar(50). Overflowing it does not fail
     * validation — it surfaces as a database integrity error mid-saga, which is
     * exactly how this limit was discovered.
     */
    @Test
    void fitsFineractsColumn() {
        assertThat(CommandKey.forStep("a-very-long-partner-subject-identifier", KEY, "LOAN_DISBURSED").value())
                .hasSizeLessThanOrEqualTo(CommandKey.MAX_LENGTH);
        assertThat(CommandKey.forResource("savings-product", "Basic Savings").value())
                .hasSizeLessThanOrEqualTo(CommandKey.MAX_LENGTH);

        assertThatThrownBy(() -> new CommandKey("x".repeat(CommandKey.MAX_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** Products are global, so two callers provisioning one must agree on the key. */
    @Test
    void resourceKeysAreCallerIndependent() {
        assertThat(CommandKey.forResource("loan-product", "Basic Loan"))
                .isEqualTo(CommandKey.forResource("loan-product", "Basic Loan"));
        assertThat(CommandKey.forResource("loan-product", "Basic Loan"))
                .isNotEqualTo(CommandKey.forResource("savings-product", "Basic Loan"));
    }

    @Test
    void rejectsABlankValue() {
        assertThatThrownBy(() -> new CommandKey("  ")).isInstanceOf(IllegalArgumentException.class);
    }
}
