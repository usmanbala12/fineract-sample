-- What Fineract says actually happened.
--
-- onboarding_request records what we asked for. This table records what the
-- platform reports it did — including changes nobody asked us about, made
-- directly in Fineract's own UI or by one of its scheduled jobs. The two
-- together are the difference between an integration and a record of the truth.
CREATE TABLE fineract_event
(
    id              BIGSERIAL PRIMARY KEY,

    -- The monotonic id Fineract assigns each outbox row.
    event_id        BIGINT       NOT NULL,

    -- From the message envelope, where Fineract documents it as being "for
    -- consumer de-duplication". Kafka delivery is at-least-once, so the UNIQUE
    -- constraint below is what stops a redelivery becoming a second row.
    idempotency_key VARCHAR(128) NOT NULL,

    type            VARCHAR(100) NOT NULL,
    category        VARCHAR(50)  NOT NULL,
    tenant_id       VARCHAR(100) NOT NULL,

    -- Pulled out of the Avro payload so events can be found by what they
    -- concern rather than only by when they arrived. Null when a payload
    -- carries no recognisable entity.
    entity_type     VARCHAR(50),
    entity_id       BIGINT,

    -- When Fineract raised it, versus when we stored it. They differ by however
    -- long the outbox and the broker took, which is worth being able to measure.
    occurred_at     TIMESTAMPTZ  NOT NULL,
    business_date   DATE,
    received_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),

    -- The decoded payload, kept whole. Projecting every field of 95 schemas into
    -- columns would be a losing race against a platform we do not control;
    -- JSONB keeps the detail queryable without pretending to model it.
    payload         JSONB,

    CONSTRAINT uq_fineract_event_idempotency_key UNIQUE (idempotency_key)
);

-- "What has happened to this loan?" — the query the read model exists for.
CREATE INDEX idx_fineract_event_entity
    ON fineract_event (entity_type, entity_id, occurred_at DESC)
    WHERE entity_id IS NOT NULL;

-- "What disbursements happened today?"
CREATE INDEX idx_fineract_event_type_time
    ON fineract_event (type, occurred_at DESC);

COMMENT ON TABLE fineract_event IS
    'Business events consumed from Fineract''s external event stream.';
