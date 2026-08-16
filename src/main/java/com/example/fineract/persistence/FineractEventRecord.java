package com.example.fineract.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

/** A row of {@code fineract_event} — one business event as Fineract reported it. */
@Entity
@Table(name = "fineract_event")
public class FineractEventRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, updatable = false)
    private long eventId;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "type", nullable = false, updatable = false, length = 100)
    private String type;

    @Column(name = "category", nullable = false, updatable = false, length = 50)
    private String category;

    @Column(name = "tenant_id", nullable = false, updatable = false, length = 100)
    private String tenantId;

    @Column(name = "entity_type", updatable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", updatable = false)
    private Long entityId;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "business_date", updatable = false)
    private LocalDate businessDate;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    /**
     * The decoded payload as JSON. Hibernate maps it straight onto {@code jsonb};
     * keeping it as a string here avoids modelling ninety-five schemas we do not
     * own, while leaving the detail queryable in PostgreSQL.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", updatable = false)
    private String payload;

    protected FineractEventRecord() {
        // for JPA
    }

    public static FineractEventRecord of(long eventId, String idempotencyKey, String type,
                                         String category, String tenantId, String entityType,
                                         Long entityId, Instant occurredAt, LocalDate businessDate,
                                         String payload) {
        FineractEventRecord record = new FineractEventRecord();
        record.eventId = eventId;
        record.idempotencyKey = idempotencyKey;
        record.type = type;
        record.category = category;
        record.tenantId = tenantId;
        record.entityType = entityType;
        record.entityId = entityId;
        record.occurredAt = occurredAt;
        record.businessDate = businessDate;
        record.receivedAt = Instant.now();
        record.payload = payload;
        return record;
    }

    public Long getId() {
        return id;
    }

    public long getEventId() {
        return eventId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getType() {
        return type;
    }

    public String getCategory() {
        return category;
    }

    public String getTenantId() {
        return tenantId;
    }

    public String getEntityType() {
        return entityType;
    }

    public Long getEntityId() {
        return entityId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public LocalDate getBusinessDate() {
        return businessDate;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getPayload() {
        return payload;
    }
}
