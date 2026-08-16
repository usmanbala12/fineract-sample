# Fineract Integration Demo

A small **Spring Boot 4.1** service that drives the **Apache Fineract** REST API:
it ensures the required products exist, then creates a **client**, opens and
activates a **savings account** (with a deposit), and applies for, approves, and
disburses a **loan** — end to end.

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

## 1. Start Fineract

```bash
docker compose up -d
docker compose logs -f fineract   # wait for the "Started ..." line
```

First boot runs Liquibase migrations and takes **~60–90 seconds**. Wait until
the health check passes:

```bash
curl -k https://localhost:8443/fineract-provider/actuator/health
# {"status":"UP"}
```

Fineract API base: `https://localhost:8443/fineract-provider/api/v1`
Default credentials: `mifos` / `password`, tenant header `default`
(all self-signed TLS and demo creds — local dev only).

## 2. Run the Spring Boot service

```bash
mvn spring-boot:run
```

It starts on **http://localhost:8080**. Connection settings live in
`src/main/resources/application.yml` under `fineract.*`.

## 3. Trigger the flow

```bash
# Full onboarding: products -> client -> savings -> loan
curl -X POST http://localhost:8080/api/onboarding/run \
  -H 'Content-Type: application/json' \
  -d '{"firstname":"Ada","lastname":"Lovelace"}'
```

Example response:

```json
{
  "clientId": 1,
  "savingsProductId": 1,
  "savingsAccountId": 1,
  "loanProductId": 1,
  "loanId": 1
}
```

Just a client:

```bash
curl -X POST http://localhost:8080/api/clients \
  -H 'Content-Type: application/json' -d '{"firstname":"Grace","lastname":"Hopper"}'
```

You can verify in Fineract, e.g.:

```bash
curl -k -u mifos:password -H 'Fineract-Platform-TenantId: default' \
  https://localhost:8443/fineract-provider/api/v1/clients
```

## How it maps to Fineract

| Step            | Endpoint                                            |
|-----------------|-----------------------------------------------------|
| Enable currency | `GET/PUT /currencies`                               |
| Savings product | `GET/POST /savingsproducts`                         |
| Loan product    | `GET/POST /loanproducts`                            |
| Client          | `POST /clients` (created active)                    |
| Savings account | `POST /savingsaccounts` + `?command=approve` + `?command=activate` |
| Deposit         | `POST /savingsaccounts/{id}/transactions?command=deposit` |
| Loan            | `POST /loans` + `?command=approve` + `?command=disburse` |

## Project layout

```
config/   FineractProperties (fineract.* binding), RestClient bean (auth, tenant, TLS)
client/   FineractApiClient (RestClient wrapper + error translation), dates, exception
dto/      request/response records
service/  Provisioning, Client, Savings, Loan, and the Onboarding orchestrator
web/      REST controller + ProblemDetail exception handler
```

## Design notes

- **Self-signed cert:** `fineract.trust-all-certs=true` builds a JDK `HttpClient`
  with a no-op trust manager that trusts any cert and skips hostname verification.
  **Dev only.** Set it to `false` and install a real trust store for anything
  beyond local use.
- **Idempotent provisioning:** a fresh tenant has no products, so the service
  creates a savings and a loan product if missing (looked up by name), making the
  demo self-contained and safe to re-run.
- **Errors surface cleanly:** non-2xx responses become a `FineractApiException`
  carrying Fineract's own error body, returned to the caller as a `ProblemDetail`.
- **Version drift:** Fineract's product/loan field requirements vary slightly by
  version. This targets the current `apache/fineract:latest` (uses
  `transactionProcessingStrategyCode: "mifos-standard-strategy"`; older builds
  used the integer `transactionProcessingStrategyId: 1`). If a create call fails,
  the response body names the missing/invalid field.

## Reset

```bash
docker compose down -v   # stops Fineract and wipes the database volume
```
