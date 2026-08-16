# Fineract Integration Demo

A **Spring Boot 4.1** service that drives the **Apache Fineract** REST API to
onboard a customer end to end: ensure the required products exist, create a
**client**, open and activate a **savings account** (with a deposit), then apply
for, approve and disburse a **loan**.

Those steps move money and cannot share a transaction with anything local, so
the flow is built as an **idempotent, resumable saga**: every run claims the
caller's `Idempotency-Key`, and each command Fineract confirms advances a durable
cursor in PostgreSQL. A retry after a timeout or a partial failure resumes the
remaining steps instead of creating a second funded account and a second
disbursed loan.

> **Spring Boot & "LTS":** Spring Boot does not designate any release as LTS;
> every minor gets the same 12-month community support window, and "Spring LTS"
> only exists as paid commercial extended support (Tanzu / OpenLogic). So the
> honest reading of "latest LTS" is the **latest stable release**, which is
> **Spring Boot 4.1.0** (June 2026, Spring Framework 7, Java 17+ baseline). This
> project uses it on **Java 21**.

## Requirements

- Docker + Docker Compose
- JDK 21
- Maven 3.9+ (`mvn`)

## 1. Start Fineract and PostgreSQL

```bash
cp .env.example .env
docker compose up -d
docker compose logs -f fineract   # wait for the "Started ..." line
```

First boot runs Liquibase migrations and takes **~60–90 seconds**. Wait until
the health check passes:

```bash
curl -k https://localhost:8443/fineract-provider/actuator/health
# {"status":"UP"}
```

| Service                | Address                                             |
|------------------------|-----------------------------------------------------|
| Fineract API           | `https://localhost:8443/fineract-provider/api/v1`   |
| PostgreSQL             | `localhost:5433`                                    |

Default Fineract credentials: `mifos` / `password`, tenant header `default`
(all self-signed TLS and demo creds — local dev only).

The compose stack creates **two** databases beyond Fineract's own: the tenant
registry, and `fineract_integration` — this service's database, owned by its own
least-privilege role. Both come from the init scripts in
`config/postgres/initdb`, which **only run on a fresh volume**. If you have a
volume from before this service gained a database, run `docker compose down -v`
first.

## 2. Run the service

```bash
mvn spring-boot:run
```

It starts on **http://localhost:8080**. Fineract connection settings live in
`src/main/resources/application.yml` under `fineract.*`; the datasource reads
`APP_DB_URL` / `APP_DB_USER` / `APP_DB_PASSWORD` from the environment and falls
back to the local-dev values in `.env.example`. Flyway applies
`db/migration/V1__create_onboarding_request.sql` on startup.

## 3. Trigger the flow

Both write endpoints **require an `Idempotency-Key` header**. They open accounts
and disburse loans, so a caller that retries after a timeout must be able to do
so without creating a second one.

```bash
# Full onboarding: products -> client -> funded savings -> disbursed loan
curl -X POST http://localhost:8080/api/onboarding/run \
  -H 'Idempotency-Key: demo-001' \
  -H 'Content-Type: application/json' \
  -d '{"firstname":"Ada","lastname":"Lovelace"}'
```

```json
{
  "idempotencyKey": "demo-001",
  "status": "COMPLETED",
  "lastCompletedStep": "LOAN_DISBURSED",
  "replayed": false,
  "attempts": 1,
  "clientId": 1,
  "savingsProductId": 1,
  "savingsAccountId": 1,
  "depositAmount": 500.000000,
  "loanProductId": 1,
  "loanId": 1
}
```

Send the **same key and body** again and nothing re-runs — the stored result
comes back with `"replayed": true`.

Just a client:

```bash
curl -X POST http://localhost:8080/api/clients \
  -H 'Idempotency-Key: demo-002' \
  -H 'Content-Type: application/json' \
  -d '{"firstname":"Grace","lastname":"Hopper"}'
```

Recover a response you lost:

```bash
curl http://localhost:8080/api/onboarding/demo-001
```

Verify against Fineract itself:

```bash
curl -k -u mifos:password -H 'Fineract-Platform-TenantId: default' \
  https://localhost:8443/fineract-provider/api/v1/clients
```

### Endpoints

| Method | Path                            | Notes                                          |
|--------|---------------------------------|------------------------------------------------|
| `POST` | `/api/onboarding/run`           | Full onboarding. Requires `Idempotency-Key`.   |
| `POST` | `/api/clients`                  | Client only. Requires `Idempotency-Key`.       |
| `GET`  | `/api/onboarding/{key}`         | State of an earlier request.                   |

### What each status means

| Status | When                                                                 |
|--------|----------------------------------------------------------------------|
| `200`  | Ran, or replayed an identical completed request.                     |
| `400`  | Missing/blank `Idempotency-Key`, or a blank name.                    |
| `404`  | `GET` for a key that was never used.                                 |
| `409`  | A run with this key is still in flight — retry once it settles.      |
| `422`  | This key is already committed to a **different** payload.            |

409 and 422 are deliberately distinct: one is a safe retry, the other never will
be, and a client needs to tell them apart.

## The saga

The flow is a linear sequence of Fineract commands. Each one that succeeds
advances `last_completed_step` in its own committed transaction:

```
PRODUCTS_READY -> CLIENT_CREATED -> SAVINGS_OPENED -> SAVINGS_APPROVED
  -> SAVINGS_ACTIVATED -> SAVINGS_FUNDED -> LOAN_APPLIED -> LOAN_APPROVED
  -> LOAN_DISBURSED
```

Claiming a key decides what happens next:

| Stored state  | Outcome                                                  |
|---------------|----------------------------------------------------------|
| *(none)*      | Insert and run from the start.                           |
| `COMPLETED`   | Replay the stored result. Nothing is called.             |
| `FAILED`      | Reopen and resume at the first step after the cursor.    |
| `IN_PROGRESS` | Refuse with 409 rather than race a live disbursement.    |

An `IN_PROGRESS` row left behind by a crash is an operator decision, not an
automatic resume — the partial index `idx_onboarding_request_unfinished` exists
to find them.

## How it maps to Fineract

| Step            | Endpoint                                                           |
|-----------------|--------------------------------------------------------------------|
| Enable currency | `GET/PUT /currencies`                                              |
| Savings product | `GET/POST /savingsproducts`                                        |
| Loan product    | `GET/POST /loanproducts`                                           |
| Client          | `POST /clients` (created active)                                   |
| Savings account | `POST /savingsaccounts` + `?command=approve` + `?command=activate` |
| Deposit         | `POST /savingsaccounts/{id}/transactions?command=deposit`          |
| Loan            | `POST /loans` + `?command=approve` + `?command=disburse`           |

## Project layout

```
config/       FineractProperties (fineract.* binding), RestClient bean (auth, tenant, TLS)
client/       FineractApiClient (RestClient wrapper + error translation), dates, exception
dto/          request/response records
idempotency/  IdempotencyKey + PayloadFingerprint value types, conflict exceptions
persistence/  OnboardingRequest entity, saga step enum, repository, transactional store
service/      Provisioning, Client, Savings, Loan + the Onboarding saga orchestrator
web/          REST controller + ProblemDetail exception handler
resources/db/migration/  Flyway migrations
```

## Design notes

- **Idempotency is enforced by the database.** `onboarding_request` has a unique
  constraint on `idempotency_key`, so two concurrent duplicates cannot both
  insert — the loser gets a constraint violation and a 409. Application-level
  checking alone would leave a race open.
- **A payload fingerprint guards the key.** Each row stores a SHA-256 of the
  request. Replaying a key with a different body is refused (422) instead of
  silently returning the first request's result.
- **No transaction spans a Fineract call.** The orchestrator is deliberately not
  `@Transactional`: that would pin a connection across every remote call and roll
  back confirmed progress the moment a later step threw. Progress is committed
  step by step via `REQUIRES_NEW` instead.
- **One method per Fineract command.** `SavingsService` and `LoanService` are
  split into `openAccount`/`approve`/`activate`/`deposit` and
  `apply`/`approve`/`disburse` — a step the orchestrator cannot observe is a step
  it cannot resume.
- **Flyway owns the schema, Hibernate validates it.** `ddl-auto: validate` turns
  drift between the migration and the entity into a startup failure.
- **Self-signed cert:** `fineract.trust-all-certs=true` builds a JDK `HttpClient`
  with a no-op trust manager that trusts any cert and skips hostname verification.
  **Dev only.** Set it to `false` and install a real trust store for anything
  beyond local use.
- **Idempotent provisioning:** a fresh tenant has no products, so the service
  creates a savings and a loan product if missing (looked up by name), making the
  demo self-contained and safe to re-run.
- **Version drift:** Fineract's field requirements vary by version. This targets
  the current `apache/fineract:latest`, which requires
  `transactionProcessingStrategyCode: "mifos-standard-strategy"` (older builds
  used the integer `transactionProcessingStrategyId: 1`), `daysInMonthType` and
  `isInterestRecalculationEnabled` on loan products, and `paymentTypeId` on
  savings transactions. If a create call fails, the response body names the
  missing field, and the failure is recorded against the request row.

## Tests

```bash
mvn test
```

- **Unit** — the saga's decisions (fresh run, replay, resume, refusal) against an
  in-memory store; the fingerprint and key value types; the step ordering, which
  is part of the schema contract.
- **Integration** — the real store, the real migration and the real constraints
  against a **PostgreSQL Testcontainer**. Not H2: the schema uses `TIMESTAMPTZ`,
  partial indexes and CHECK constraints, and the idempotency guarantee rests on a
  unique constraint, so simulating it elsewhere would test the simulation.
  Requires a running Docker daemon.
- **Web** — the HTTP contract via `@WebMvcTest`: the mandatory header, rejected
  blank names, and the 409/422 distinction.

## Reset

```bash
docker compose down -v   # stops everything and wipes both databases
```
