# Fineract Integration Demo

A **Spring Boot 4.1** service that drives the **Apache Fineract** REST API to
onboard a customer end to end: ensure the required products exist, create a
**client**, open and activate a **savings account** (with a deposit), then apply
for, approve and disburse a **loan**.

The endpoints are protected as an **OAuth2 resource server**: callers present a
JWT, roles decide what they may do, and the token's subject owns the idempotency
keys it uses.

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
- JDK 21 and Maven 3.9+ — only if you run the service outside a container

## Everything in containers

```bash
cp .env.example .env
docker compose --profile app up -d --build
```

That builds the service image and starts it alongside Fineract and PostgreSQL.
The API is then on **http://localhost:8080**; skip to [Get a token](#3-get-a-token).

The `app` profile is opt-in because the usual loop is to run the dependencies in
Docker and the service from your IDE. That is the path the next two sections
describe.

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
| Kafka                  | `localhost:29092` (host), `kafka:9092` (containers) |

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
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

The `dev` profile is required locally. It collects every local-only convenience
in one file, `application-dev.yml`, so it is obvious what a real deployment must
not inherit:

- an in-memory JWT issuer, instead of trusting a real identity provider
- trusting Fineract's self-signed certificate

Without it — and without
`spring.security.oauth2.resourceserver.jwt.issuer-uri` — startup fails. That is
deliberate: the alternative is an API that disburses loans and accepts any
certificate by default.

It starts on **http://localhost:8080**. Flyway applies the migrations in
`db/migration` on startup.

### Configuration

Every setting is environment-overridable; the fallbacks are the documented
defaults of the local demo containers.

| Variable                   | Default                                              |
|----------------------------|------------------------------------------------------|
| `APP_DB_URL`               | `jdbc:postgresql://localhost:5433/fineract_integration` |
| `APP_DB_USER`              | `fineract_app`                                       |
| `APP_DB_PASSWORD`          | `fineractapppwd`                                     |
| `FINERACT_BASE_URL`        | `https://localhost:8443/fineract-provider/api/v1`    |
| `FINERACT_TENANT`          | `default`                                            |
| `FINERACT_USERNAME`        | `mifos`                                              |
| `FINERACT_PASSWORD`        | `password`                                           |
| `FINERACT_TRUST_ALL_CERTS` | `false` (the `dev` profile sets it true)             |
| `FINERACT_CONNECT_TIMEOUT` | `5s`                                                 |
| `FINERACT_READ_TIMEOUT`    | `20s`                                                |
| `KAFKA_BOOTSTRAP_SERVERS`  | `localhost:29092`                                    |
| `FINERACT_EVENTS_TOPIC`    | `fineract-external-events`                           |
| `FINERACT_EVENTS_CONSUMER_ENABLED` | `true` (off leaves the rest working)         |

## 3. Get a token

Under the `dev` profile only, mint one locally:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/dev/token \
  -H 'Content-Type: application/json' \
  -d '{"subject":"partner-a","roles":["ONBOARDING_WRITE"]}' \
  | python3 -c 'import sys,json; print(json.load(sys.stdin)["access_token"])')
```

| Role               | Grants                                              |
|--------------------|-----------------------------------------------------|
| `ONBOARDING_WRITE` | Run onboarding, create clients, read requests.      |
| `ONBOARDING_READ`  | Read requests only.                                 |
| `MONITORING`       | Scrape `/actuator/prometheus`. Not a business role. |

Roles travel in the token's `roles` claim. Anything not explicitly granted is
denied — a new endpoint is unreachable until someone opens it deliberately.

## 4. Trigger the flow

Both write endpoints **require an `Idempotency-Key` header**. They open accounts
and disburse loans, so a caller that retries after a timeout must be able to do
so without creating a second one.

```bash
# Full onboarding: products -> client -> funded savings -> disbursed loan
curl -X POST http://localhost:8080/api/onboarding/run \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Idempotency-Key: demo-001' \
  -H 'Content-Type: application/json' \
  -d '{"firstname":"Ada","lastname":"Lovelace"}'
```

```json
{
  "idempotencyKey": "demo-001",
  "requestedBy": "partner-a",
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
  -H "Authorization: Bearer $TOKEN" \
  -H 'Idempotency-Key: demo-002' \
  -H 'Content-Type: application/json' \
  -d '{"firstname":"Grace","lastname":"Hopper"}'
```

Recover a response you lost:

```bash
curl http://localhost:8080/api/onboarding/demo-001 -H "Authorization: Bearer $TOKEN"
```

Verify against Fineract itself:

```bash
curl -k -u mifos:password -H 'Fineract-Platform-TenantId: default' \
  https://localhost:8443/fineract-provider/api/v1/clients
```

### Endpoints

| Method | Path                            | Notes                                          |
|--------|---------------------------------|------------------------------------------------|
| `POST` | `/api/onboarding/run`           | Full onboarding. `ONBOARDING_WRITE`.           |
| `POST` | `/api/clients`                  | Client only. `ONBOARDING_WRITE`.               |
| `GET`  | `/api/onboarding/{key}`         | State of an earlier request. Either role.      |
| `GET`  | `/api/onboarding/{key}/events`  | What Fineract reports it did. Either role.     |
| `POST` | `/dev/token`                    | Mint a token. **`dev` profile only.**          |
| `GET`  | `/actuator/health`              | Public.                                        |
| `GET`  | `/actuator/prometheus`          | Metrics. `MONITORING`.                         |
| `GET`  | `/swagger-ui.html`              | API docs. **`dev` profile only.**              |

All three `/api` endpoints require `Idempotency-Key` on writes and a bearer token
throughout.

### What each status means

| Status | When                                                                 |
|--------|----------------------------------------------------------------------|
| `200`  | Ran, or replayed an identical completed request.                     |
| `400`  | Missing/blank `Idempotency-Key`, or a blank name.                    |
| `401`  | No token, or one that fails validation.                              |
| `403`  | Valid token, but the role does not grant this operation.             |
| `404`  | `GET` for a key **you** never used.                                  |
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

**Keys are scoped to the caller.** The unique constraint is on
`(requested_by, idempotency_key)`, not the key alone. Two clients may pick the
same key string without colliding, and neither can replay the other's request —
which would otherwise hand them someone else's client and loan identifiers.

## Talking to Fineract

Every call is bounded, retried where that is safe, and idempotent upstream as
well as downstream.

- **Timeouts.** A connect timeout only covers the handshake; the read timeout is
  the one that stops a stalled upstream holding a request thread indefinitely.
- **Retry.** Transient failures only — a timeout, a 5xx, a 429 — with jittered
  exponential backoff. A 400 is not retried: Fineract looked at the request and
  rejected it, so sending it again just fails more slowly.
- **Upstream idempotency.** Retrying a disbursement would be reckless on its own.
  Fineract deduplicates commands presenting an `Idempotency-Key` it has already
  executed, so every state-changing call carries one, derived from
  `(caller, their key, saga step)`. The same step produces the same key on every
  attempt — in this process or a later one — so a retry collapses into the
  original command rather than issuing a second.

That derivation is a digest, not the caller's key verbatim: their key is their
identifier and does not belong in another system's tables. It is truncated to 32
hex characters because Fineract stores it in a `varchar(50)`, and overflowing
that surfaces as a database integrity error partway through the saga rather than
as a validation failure.

`FineractApiClient` takes a `CommandKey` on every state-changing method. A
signature that let you omit it would eventually be used to retry a disbursement
without one.

## Observability

- **Correlation ids.** Every request gets one — inbound `X-Correlation-Id` if
  supplied, generated otherwise — echoed in the response, present in every log
  line for that request, and returned as the `reference` on an error. A caller
  reporting a failure hands over exactly the string needed to find the logs.
- **Metrics.** Prometheus format at `/actuator/prometheus`, including HTTP
  timings and Hikari pool state. Behind a `MONITORING` role; in production these
  belong on a separate management port reachable only from inside the cluster,
  and the role keeps them closed until that exists.
- **API docs.** OpenAPI at `/v3/api-docs`, Swagger UI at `/swagger-ui.html`,
  both exposed by the `dev` profile only.

## Consuming Fineract's event stream

The onboarding tables record what we asked for. This records what the platform
says it did — including changes nobody asked us about, made in Fineract's own UI
or by one of its scheduled jobs.

Fineract writes business events to an outbox table, and a scheduled job
("Send Asynchronous Events", every minute) publishes them to Kafka. Enabling it
takes two things:

```bash
# 1. the producer, in compose.yml
FINERACT_EXTERNAL_EVENTS_ENABLED: "true"
FINERACT_EXTERNAL_EVENTS_KAFKA_ENABLED: "true"

# 2. the event types, which are tenant data rather than configuration
curl -k -u mifos:password -H 'Fineract-Platform-TenantId: default' \
  -H 'Content-Type: application/json' \
  -X PUT https://localhost:8443/fineract-provider/api/v1/externalevents/configuration \
  -d '{"externalEventConfigurations":{"ClientCreateBusinessEvent":true,
       "SavingsApproveBusinessEvent":true,"SavingsActivateBusinessEvent":true,
       "SavingsDepositBusinessEvent":true,"LoanApprovedBusinessEvent":true,
       "LoanDisbursalBusinessEvent":true}}'
```

All 146 types ship disabled; the platform raises nothing until you say so.

Then:

```bash
curl http://localhost:8080/api/onboarding/demo-001/events -H "Authorization: Bearer $TOKEN"
```

returns everything Fineract raised for the client, savings account and loan that
request created — a deposit posted directly in Fineract included.

### The Avro problem, and how it is handled

Messages are Avro, and `fineract-avro-schemas` **is not published to Maven
Central** — it exists only inside the platform's distribution. So the schemas are
vendored into `src/main/resources/avro/`, with two caveats worth knowing:

- They are Fineract's files with its build-time `bigdecimal` template resolved
  inline, which is the substitution its own Gradle build performs before
  compiling them. Copied verbatim, they do not parse.
- They pin this service to one Fineract build. A schema registry is the real
  answer; vendoring is what is available without one.

Avro has no import statement and the schemas reference each other across files,
so `FineractSchemas` resolves the load order rather than hard-coding it: parse
what parses, repeat, stop when a pass adds nothing.

The wire format is Avro **single-object encoding** — two magic bytes, a schema
fingerprint, then the body. The fingerprint is checked, not skipped: if
Fineract's envelope changes, decoding fails loudly instead of misreading every
field by one position.

### What the read model records

| Column | |
|---|---|
| `idempotency_key` | from the envelope, where Fineract documents it "for consumer de-duplication". Unique — Kafka is at-least-once, so a redelivery must be a no-op |
| `entity_type` / `entity_id` | what the event was about, so events can be found by account rather than only by arrival |
| `occurred_at` vs `received_at` | the gap is the outbox job plus the broker, and it is worth being able to measure |
| `payload` | the decoded payload as `jsonb` — projecting every field of ninety-five schemas into columns would be a losing race against a platform we do not control |

Payload JSON is Avro's union encoding, so a nullable field reads as
`{"long": 9}` rather than `9`. That is faithful to the schema rather than
convenient, which is the right trade for an audit record.

An event naming an account uses that account, not the payload's own `id`: a
transaction's id identifies the transaction, and filing a deposit under it would
attribute it to an account that does not exist.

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
Dockerfile    multi-stage build; layered jar, non-root runtime
config/       FineractProperties (fineract.* binding), RestClient bean (auth, tenant, TLS)
client/       FineractApiClient (RestClient wrapper, retry, error translation), dates, exception
codes/        Fineract's enumerated request codes as types
events/       Avro schema registry, message decoder, Kafka consumer
dto/          request/response records
idempotency/  IdempotencyKey, PayloadFingerprint, CommandKey; conflict exceptions
security/     resource-server config, roles; dev/ holds the dev-profile token issuer
persistence/  OnboardingRequest entity, saga step enum, repository, transactional store
service/      Provisioning, Client, Savings, Loan + the Onboarding saga orchestrator
web/          REST controller + ProblemDetail exception handler
resources/db/migration/  Flyway migrations
```

## Design notes

- **Idempotency is enforced by the database.** `onboarding_request` has a unique
  constraint on `(requested_by, idempotency_key)`, so two concurrent duplicates
  cannot both insert — the loser gets a constraint violation and a 409.
  Application-level checking alone would leave a race open.
- **Deny by default.** The filter chain ends in `anyRequest().denyAll()`, so an
  endpoint is unreachable until it is explicitly granted rather than open until
  someone notices. Only `/actuator/health` is public.
- **No private key in the repository.** The `dev` profile generates an RSA
  keypair at startup and never writes it to disk; tokens do not survive a
  restart. Production validates against a real IdP's JWKS instead.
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
- **Fineract's codes are types, not integers.** Its API takes bare numbers —
  `"amortizationType": 1`, `"interestType": 0`. Passing those around as
  `Integer` leaves every call site one transposition away from a mis-booked
  loan, with only a trailing comment to catch it. The `codes` package makes them
  enums that serialise back to the same bare numbers via `@JsonValue`, so the
  wire format is untouched. The ids were read from the platform's own
  `/template` endpoints and are pinned by tests. Two of them are worth knowing:
  `interestType` is 0 for declining balance and 1 for flat, and `daysInMonthType`
  30 means Fineract's *days360* option. Offices and payment types stay plain
  constants — they are tenant rows an administrator can add to, not a fixed
  enumeration.
- **Self-signed cert, off by default.** `fineract.trust-all-certs` builds a JDK
  `HttpClient` with a no-op trust manager that trusts any certificate and skips
  hostname verification. It defaults to `false`; only the `dev` profile turns it
  on, for the local container. An insecure setting that has to be asked for is
  very different from one you have to remember to remove.
- **Upstream errors do not reach the caller.** Fineract's error bodies name
  internal parameters, validation codes and platform versions. They go to the log
  and onto the request row; the response carries a 502 and a reference to quote.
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
- **Web** — the HTTP contract via `@WebMvcTest`: 401 unauthenticated, 403 for a
  read-only caller attempting to onboard, the mandatory header, rejected blank
  names, and the 409/422 distinction. Requests are authorised through the same
  claim-to-authority mapping production uses, not a hand-built stand-in.
- **Isolation** — that one caller cannot replay or read another's idempotency
  key, at both the service and the database layer, and that upstream error detail
  never reaches the response body.
- **Events** — that all ninety-five vendored schemas resolve, that the envelope
  decodes, that a changed envelope fingerprint is rejected, that an unknown
  payload schema still yields a usable record, and that a transaction is
  attributed to its account rather than to itself.
- **Resilience** — which failures are transient enough to retry, and that the
  upstream command key is identical across attempts, distinct per step, and short
  enough for Fineract's column.
- **Wire format** — that every typed code still serialises to the bare integer or
  string Fineract expects, so the typing costs nothing outside this codebase.

CI runs the same `mvn verify` on every push and pull request, then analyses the
result, rebuilds the container image, and reviews dependencies for known
advisories on PRs — see `.github/workflows/ci.yml`.

## Static analysis

`mvn verify` also writes a JaCoCo report to `target/site/jacoco/`. CI then runs
`mvn sonar:sonar`, which uploads that report to SonarQube Cloud alongside the
analysis, reusing the `target/` directory rather than compiling or testing twice.
Line coverage currently sits just under 70%.

The project coordinates are in `pom.xml` (`sonar.organization`,
`sonar.projectKey`); the credential is a repository secret, `SONAR_TOKEN`. The
step is skipped when that secret is absent, so pull requests from forks — which
GitHub never gives secrets to — still build instead of failing on a missing
credential.

Two things on the SonarQube Cloud side are load-bearing:

- **Automatic Analysis has to be off.** The two analysis methods are mutually
  exclusive — SonarQube Cloud rejects a CI-submitted report while its own scan is
  enabled, and that rejection fails the build. Toggle it off on the project's
  **Administration → Analysis Method** page.
- **The quality gate does not block the build.** `sonar.qualitygate.wait` is
  deliberately unset, so a failing gate is reported on the pull request without
  failing CI. Worth setting once coverage on new code reliably clears the bar;
  before then it would block every push.

## Dependency and image scanning

Snyk runs twice per build, because the two scans answer different questions:

- **`snyk test`** walks the Maven dependency tree, including the transitives the
  pom never names.
- **`snyk container test`** scans the runtime image — the Alpine base and the
  JRE. Neither appears in the pom, so the dependency scan cannot see them.

Both publish SARIF to GitHub **Code scanning** under distinct categories
(`snyk-oss`, `snyk-container`); sharing a category would make each upload
overwrite the other. Findings land in the repository's **Security** tab.

The credential is a repository secret, `SNYK_TOKEN` — Snyk account settings, then
Auth Token. As with the Sonar step, both scans skip when it is absent, so forks
still build. Neither fails the build: `continue-on-error` is set so a finding
still reaches Code scanning instead of aborting the job before the upload, and
the alert is the signal. Remove it from either step to make that scan blocking.

This overlaps `dependency-review-action` only partly. That one blocks a pull
request that *introduces* an advisory; Snyk inventories what the branch already
carries, and what the base image drags in underneath it.

## Reset

```bash
docker compose down -v   # stops everything and wipes both databases
```
