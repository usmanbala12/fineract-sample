package com.example.fineract.idempotency;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayloadFingerprintTest {

    @Test
    void isStableForTheSameFields() {
        assertThat(PayloadFingerprint.of("FULL_ONBOARDING", "Ada", "Lovelace"))
                .isEqualTo(PayloadFingerprint.of("FULL_ONBOARDING", "Ada", "Lovelace"));
    }

    @Test
    void differsWhenAnyFieldDiffers() {
        PayloadFingerprint ada = PayloadFingerprint.of("FULL_ONBOARDING", "Ada", "Lovelace");

        assertThat(PayloadFingerprint.of("FULL_ONBOARDING", "Grace", "Lovelace")).isNotEqualTo(ada);
        assertThat(PayloadFingerprint.of("FULL_ONBOARDING", "Ada", "Hopper")).isNotEqualTo(ada);
        assertThat(PayloadFingerprint.of("CLIENT_ONLY", "Ada", "Lovelace")).isNotEqualTo(ada);
    }

    /**
     * The separator earns its keep here: joined naively, ("ab","c") and ("a","bc")
     * would hash identically and one payload could impersonate another.
     */
    @Test
    void doesNotCollideAcrossFieldBoundaries() {
        assertThat(PayloadFingerprint.of("ab", "c")).isNotEqualTo(PayloadFingerprint.of("a", "bc"));
    }

    @Test
    void isASha256HexDigest() {
        assertThat(PayloadFingerprint.of("Ada").value())
                .hasSize(64)
                .matches("[0-9a-f]{64}");
    }

    @Test
    void rejectsAValueThatIsNotADigest() {
        assertThatThrownBy(() -> new PayloadFingerprint("too-short"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
