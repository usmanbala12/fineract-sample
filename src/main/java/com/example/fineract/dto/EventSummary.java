package com.example.fineract.dto;

import com.example.fineract.persistence.FineractEventRecord;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One thing Fineract reports having done.
 *
 * <p>The decoded payload is deliberately not included: a single loan payload
 * runs to hundreds of fields, and this endpoint answers "what happened, to
 * what, when". The full payload stays queryable as {@code jsonb} on
 * {@code fineract_event}.
 *
 * <p>{@code receivedAt} is kept alongside {@code occurredAt} because the gap
 * between them is the end-to-end lag of Fineract's outbox job plus the broker,
 * and that is worth being able to see.
 */
public record EventSummary(
        long eventId,
        String type,
        String category,
        String entityType,
        Long entityId,
        Instant occurredAt,
        LocalDate businessDate,
        Instant receivedAt
) {

    public static EventSummary of(FineractEventRecord record) {
        return new EventSummary(
                record.getEventId(),
                record.getType(),
                record.getCategory(),
                record.getEntityType(),
                record.getEntityId(),
                record.getOccurredAt(),
                record.getBusinessDate(),
                record.getReceivedAt());
    }
}
