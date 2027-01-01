![Concurrent Banking Test System — three withdrawals against 1,000 TRY](docs/images/overview.svg)

<div align="center">

[![PostgreSQL CI](https://github.com/siretulasli/concurrent-banking-system/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/siretulasli/concurrent-banking-system/actions/workflows/verify.yml)
![Java 21](https://img.shields.io/badge/Java-21-16344f)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-17695f?logo=springboot&logoColor=white)
![PostgreSQL 17](https://img.shields.io/badge/PostgreSQL-17-315b83?logo=postgresql&logoColor=white)
![k6](https://img.shields.io/badge/k6-6652ae?logo=k6&logoColor=white)

**[Run locally](#quick-start) · [API](#api) · [Locking](#concurrency-design) · [Tests](#verification) · [Benchmarks](#single-account-contention)**

</div>

## Can three withdrawals spend the same money twice?

The browser sends **800, 500 and 300 TRY** requests in parallel against a single account holding **1,000 TRY**. When all three requests reach a business decision, the order determines which withdrawals succeed.

| First withdrawal approved | Paid out | Declined | Final balance |
|---|---|---|---:|
| 800 TRY | 800 TRY | 500 and 300 TRY | **200 TRY** |
| 500 or 300 TRY | 500 + 300 TRY | 800 TRY | **200 TRY** |

The final number alone can hide a duplicate receipt. The experiment also checks the ledger entries and their IDs.

### Inside the lab

![Turkish demo showing an 800 TRY withdrawal, two rejected requests and a 200 TRY balance alongside the account history](docs/images/demo.png)

*Captured in the local in-memory demo. The PostgreSQL measurements below come from separate k6 runs. All accounts use synthetic data.*

## Quick start

Use JDK 21. The Maven Wrapper downloads build dependencies on first use.

| Mode | Windows | URL | Storage |
|---|---|---|---|
| Demo | Double-click `Demo.cmd` | http://127.0.0.1:18081 | In memory until exit, serialized writes |
| PostgreSQL | Start Docker Desktop, then double-click `PostgreSQL.cmd` | http://127.0.0.1:18080 | PostgreSQL 17, named volume |

Click **Deneyi başlat** for a fresh account and three parallel requests. Use **Hesap aç** twice to try a transfer. Account shortcuts are browser-local. The history endpoint returns the latest 100 successful movements per account.

<details>
<summary>Manual setup on Linux, macOS and Windows</summary>

From a clean checkout on Linux or macOS, run

```sh
# First run only. Replace the placeholder with a random alphanumeric password.
cp .env.example .env
# Edit .env before continuing.
docker compose up -d --wait
sh mvnw verify
java -jar target/concurrent-banking-system-0.0.1-SNAPSHOT.jar
```

Manual launch defaults to http://127.0.0.1:8080. On Windows use `.\mvnw.cmd` in place of `sh mvnw`. For a database-free launch, use `sh mvnw spring-boot:run -Dspring-boot.run.profiles=demo`.

[API checks](checks.mjs) · [Transaction service](src/main/java/io/github/siretulasli/banking/Bank.java) · [Integration tests](src/test/java/io/github/siretulasli/banking/TransferIntegrationTest.java)

The Windows database launcher generates a password if .env is absent. Never commit it. Set `BANK_PORT=25432` in .env before first start if host port 15432 is busy. PostgreSQL initializes its password only when the volume is empty. Stop Java with Ctrl+C and the database with `docker compose stop`.

</details>

## API

| Method | Path | Result |
|---|---|---|
| GET | /api/mode | Active storage backend |
| POST | /api/accounts | New zero-balance account (201) |
| GET | /api/accounts/{id} | Balance, account number and version |
| GET | /api/accounts/{id}/transactions | Latest receipts |
| POST | /api/transactions?mode=PESSIMISTIC | Deposit, withdrawal or transfer |

Use `Content-Type: application/json` and a unique `Idempotency-Key` header for each new movement. Example request bodies, assuming accounts 1 and 2 exist:

```json
{"type":"DEPOSIT","destinationId":1,"amount":"1000.00"}
```
```json
{"type":"WITHDRAWAL","sourceId":1,"amount":"30.00"}
```
```json
{"type":"TRANSFER","sourceId":1,"destinationId":2,"amount":"25.50"}
```

Successful retries return the original receipt. Reusing a key with different details returns 409. Rejected attempts release the key. Account creation always creates a fresh ID. Invalid input returns 400, missing accounts 404, insufficient funds 409 and exhausted contention retries 503.

## Concurrency design

```mermaid
flowchart TD
    A["Validated request"] --> B["Acquire lock for the idempotency key"]
    B --> C{"Receipt exists?"}
    C -->|Yes| D["Replay receipt or return 409 for a different payload"]
    C -->|No| E{"Locking policy"}
    E -->|Pessimistic| F["Lock accounts by ascending ID"]
    E -->|Optimistic| G["Check account versions on write"]
    F --> H["Commit balances and receipt together"]
    G -->|Versions match| H
    G -->|Conflict| I["Roll back and retry in a fresh transaction"]
    I --> B
```

- `BankApi` validates requests. `Bank` runs each attempt in a READ COMMITTED transaction. PostgreSQL commits the receipt and all balance changes together.
- A transaction-scoped advisory lock serializes requests sharing a key. A unique constraint protects the stored key. The same key is global across accounts.
- **PESSIMISTIC** locks rows in ascending ID order, including for opposite transfers. **OPTIMISTIC** uses JPA `@Version` and restarts the whole transaction on contention. After three failed optimistic attempts the fourth attempt uses an ordered write lock. The UI labels this hybrid policy explicitly. Use commit `fee8be1` for the original optimistic-only strategy (12 attempts).
- Java `BigDecimal` and PostgreSQL `NUMERIC(19,2)` preserve cents. Database constraints cover balances, amounts, transfer direction and account references. See [schema.sql](src/main/resources/schema.sql).
- Demo mode uses a synchronized in-memory ledger. Compare lock strategies only with PostgreSQL.

## Verification

Run `sh mvnw verify` with a dedicated database. With the API running on 8080, run `node checks.mjs` (Node 20+). For a Windows launcher set `$env:BANK_HTTP_PORT='18080'` for PostgreSQL or `'18081'` for demo in PowerShell. Checks create synthetic accounts.

The [CI workflow](.github/workflows/verify.yml) starts PostgreSQL 17, runs JUnit, packages the application and exercises its HTTP endpoints. Coverage includes eight simultaneous retries of one deposit, payload conflicts, invalid amounts, parallel withdrawals, opposite transfers and rollback after a recipient exceeds the maximum balance.

## Single-account contention

![Measured p95 HTTP latency in milliseconds for four local k6 runs. Exact values appear in the results table.](docs/images/latency.svg)

The optimistic-only run recorded **150 unsuccessful attempts**. With the ordered-lock fallback, all **9,681** deposits succeeded. Pessimistic locking had the lowest p95 in both pairs of runs.

Run the PostgreSQL launcher on 18080, then:

```sh
k6 run -e MODE=PESSIMISTIC load.js
k6 run -e MODE=OPTIMISTIC load.js
```

Each run opens a fresh account. Six virtual users repeatedly deposit one kuruş for 15 seconds. Compare error rate and p95 latency alongside throughput. Retain the same database, hardware and workload for both runs.

### Observations on Windows 11, Java 21, PostgreSQL 18.7 and k6 2.4

| Policy | Successful deposits / attempted | HTTP p95 | SQL balance |
|---|---:|---:|---:|
| Pessimistic, baseline | 9,179 / 9,179 | 18.36 ms | 91.79 TRY |
| Optimistic only, baseline | 8,196 / 8,346 | 78.23 ms | 81.96 TRY |
| Pessimistic, repeat | 12,310 / 12,310 | 14.48 ms | 123.10 TRY |
| Optimistic with fallback | 9,681 / 9,681 | 48.30 ms | 96.81 TRY |

The original optimistic run missed the 100% check threshold. All 8,196 successful receipts reconciled with the balance. The hybrid repeat had zero failed checks. These are individual short local runs, with setup included in HTTP latency and excluded from deposit counts. Machine load and JVM warm-up affect these figures. They do not predict production performance.

## Scope and limitations

This is an educational single-currency simulator. No real credentials or customer data are required. It does not provide authorization, a durable failed-attempt audit log or production migrations. CI uses PostgreSQL 17 and the local benchmark used PostgreSQL 18.7.
