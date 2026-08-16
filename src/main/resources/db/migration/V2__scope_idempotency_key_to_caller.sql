-- Record who asked, and scope idempotency keys to them.
--
-- Until now the key was globally unique. Once callers are authenticated that is
-- a leak as much as a collision: a replay is answered from the stored row, so
-- caller B presenting caller A's key with the same payload would have received
-- A's client and loan identifiers. Keys are per-caller, exactly as they are with
-- any payment provider.
ALTER TABLE onboarding_request
    ADD COLUMN requested_by VARCHAR(128);

-- Rows predate authentication; label them rather than guess an owner.
UPDATE onboarding_request
SET requested_by = 'unauthenticated-legacy'
WHERE requested_by IS NULL;

ALTER TABLE onboarding_request
    ALTER COLUMN requested_by SET NOT NULL;

ALTER TABLE onboarding_request
    DROP CONSTRAINT uq_onboarding_request_idempotency_key;

ALTER TABLE onboarding_request
    ADD CONSTRAINT uq_onboarding_request_caller_key
        UNIQUE (requested_by, idempotency_key);

-- "What has this caller been doing lately?" — the audit query.
CREATE INDEX idx_onboarding_request_caller_recent
    ON onboarding_request (requested_by, created_at DESC);

COMMENT ON COLUMN onboarding_request.requested_by IS
    'JWT subject of the caller that claimed this idempotency key.';
