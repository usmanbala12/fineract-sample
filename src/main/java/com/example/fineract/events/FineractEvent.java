package com.example.fineract.events;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * A decoded business event: the envelope Fineract wraps every message in, the
 * entity it concerns, and the payload rendered as JSON.
 *
 * <p>Deliberately our type rather than Fineract's generated Avro class. Avro
 * stops at the edge of this package; nothing downstream knows the stream exists.
 */
public record FineractEvent(
        long eventId,
        String idempotencyKey,
        String type,
        String category,
        String tenantId,
        Instant occurredAt,
        LocalDate businessDate,
        EntityReference entity,
        String payloadJson
) {

    public Optional<EntityReference> entityReference() {
        return Optional.ofNullable(entity);
    }
}
