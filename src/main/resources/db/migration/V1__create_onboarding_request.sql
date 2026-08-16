-- The local record of every onboarding attempt.
--
-- Fineract stays the system of record for customers, balances and loans. This
-- table records what we ASKED Fineract to do, keyed by the caller's idempotency
-- key, so that a retry after a partial failure resumes the remaining steps
-- instead of creating a second client with a second funded account and a second
-- disbursed loan.
CREATE TABLE onboarding_request
(
    id                  BIGSERIAL PRIMARY KEY,

    -- Supplied by the caller in the `Idempotency-Key` header. The UNIQUE
    -- constraint (not an application-level check) is what makes two concurrent
    -- duplicate requests safe: the loser gets a constraint violation, never a
    -- second disbursement.
    idempotency_key     VARCHAR(128) NOT NULL,

    -- SHA-256 of the canonical request payload. Lets us reject a key that is
    -- replayed with a *different* body rather than silently returning the
    -- original result.
    payload_fingerprint VARCHAR(64)  NOT NULL,

    request_type        VARCHAR(32)  NOT NULL,
    status              VARCHAR(16)  NOT NULL,

    firstname           VARCHAR(100) NOT NULL,
    lastname            VARCHAR(100) NOT NULL,

    -- Saga cursor. The onboarding flow is a linear sequence of Fineract commands
    -- that cannot share a transaction with our database, so we advance this
    -- cursor in its own committed transaction after each command succeeds.
    -- NULL means no step has completed yet. A retry replays everything strictly
    -- after this step.
    last_completed_step VARCHAR(32),

    -- The step we were attempting when the run failed, plus the upstream detail.
    -- Stored rather than derived from last_completed_step: this is an audit row
    -- and must stay interpretable even if the step sequence changes later.
    failed_step         VARCHAR(32),
    failure_detail      TEXT,

    -- Identifiers Fineract handed back, recorded alongside the cursor.
    client_id           BIGINT,
    savings_product_id  BIGINT,
    savings_account_id  BIGINT,
    deposit_amount      NUMERIC(19, 6),
    loan_product_id     BIGINT,
    loan_id             BIGINT,

    attempts            INTEGER      NOT NULL DEFAULT 1,
    version             BIGINT       NOT NULL DEFAULT 0,

    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    completed_at        TIMESTAMPTZ,

    CONSTRAINT uq_onboarding_request_idempotency_key
        UNIQUE (idempotency_key),
    CONSTRAINT ck_onboarding_request_status
        CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_onboarding_request_type
        CHECK (request_type IN ('FULL_ONBOARDING', 'CLIENT_ONLY')),
    CONSTRAINT ck_onboarding_request_step
        CHECK (last_completed_step IS NULL OR last_completed_step IN (
            'CLIENT_CREATED', 'PRODUCTS_READY', 'SAVINGS_OPENED', 'SAVINGS_APPROVED',
            'SAVINGS_ACTIVATED', 'SAVINGS_FUNDED', 'LOAN_APPLIED', 'LOAN_APPROVED',
            'LOAN_DISBURSED')),
    -- A completed request has a completion timestamp; an incomplete one does not.
    CONSTRAINT ck_onboarding_request_completed_at
        CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);

-- Operational query: "what is stuck or needs resuming?". Partial, because
-- COMPLETED rows are the overwhelming majority and are never scanned this way,
-- which keeps the index small enough to stay cached.
CREATE INDEX idx_onboarding_request_unfinished
    ON onboarding_request (status, updated_at)
    WHERE status <> 'COMPLETED';

-- Support "show me the request that created this Fineract client".
CREATE INDEX idx_onboarding_request_client_id
    ON onboarding_request (client_id)
    WHERE client_id IS NOT NULL;

COMMENT ON TABLE onboarding_request IS
    'Idempotency and saga-progress record for onboarding runs driven against Apache Fineract.';
