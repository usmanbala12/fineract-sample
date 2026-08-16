package com.example.fineract.idempotency;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotencyKeyTest {

    @Test
    void trimsSurroundingWhitespace() {
        assertThat(IdempotencyKey.of("  abc-123  ").value()).isEqualTo("abc-123");
    }

    @Test
    void rejectsNullBlankAndOversizedKeys() {
        assertThatThrownBy(() -> IdempotencyKey.of(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyKey.of("   ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> IdempotencyKey.of("x".repeat(IdempotencyKey.MAX_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void acceptsAKeyAtTheLengthLimit() {
        String atLimit = "x".repeat(IdempotencyKey.MAX_LENGTH);
        assertThat(IdempotencyKey.of(atLimit).value()).hasSize(IdempotencyKey.MAX_LENGTH);
    }
}
