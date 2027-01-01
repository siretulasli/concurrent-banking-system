# Concurrent Banking Test System

[![PostgreSQL CI](https://github.com/siretulasli/concurrent-banking-system/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/siretulasli/concurrent-banking-system/actions/workflows/verify.yml)

**Can three simultaneous withdrawals spend the same money twice?** This Java 21 / Spring Boot lab sends 800, 500 and 300 TRY requests to an account holding 1,000 TRY. The browser shows the outcome of each request and checks the final balance against the ledger.

With sufficient infrastructure capacity and no other transactions, either 800 succeeds alone or 500 and 300 succeed together. Both leave **200 TRY**. Checking the balance alone would miss an extra receipt, so the experiment also checks the movement count and IDs.

Local simulation with synthetic data only. No authentication, real payments or external banking integrations. The UI is in Turkish.

## Quick start

Use JDK 21. The Maven Wrapper downloads build dependencies on first use.

| Mode | Windows | URL | Storage |
|---|---|---|---|
| Demo | Double-click `Demo.cmd` | http://127.0.0.1:18081 | In memory until exit, serialized writes |
| PostgreSQL | Start Docker Desktop, then double-click `PostgreSQL.cmd` | http://127.0.0.1:18080 | PostgreSQL 17, named volume |

Click **Deneyi başlat** for a fresh account and three parallel requests. Use **Hesap aç** twice to try a transfer. Account shortcuts are browser-local. The history endpoint returns the latest 100 successful movements per account.

For a manual start from a clean checkout on Linux/macOS:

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

- `BankApi` validates requests. `Bank` runs each attempt in a READ COMMITTED transaction. PostgreSQL commits the receipt and all balance changes together.
- A transaction-scoped advisory lock serializes requests sharing a key. A unique constraint protects the stored key. The same key is global across accounts.
- **PESSIMISTIC** locks rows in ascending ID order, including for opposite transfers. **OPTIMISTIC** uses JPA `@Version` and restarts the whole transaction on contention. After three failed optimistic attempts the fourth attempt uses an ordered write lock. The UI labels this hybrid policy explicitly. Use commit `fee8be1` for the original optimistic-only strategy (12 attempts).
- Java `BigDecimal` and PostgreSQL `NUMERIC(19,2)` preserve cents. Database constraints cover balances, amounts, transfer direction and account references. See [schema.sql](src/main/resources/schema.sql).
- Demo mode uses a synchronized in-memory ledger. Compare lock strategies only with PostgreSQL.

## Verification

Run `sh mvnw verify` with a dedicated database. With the API running on 8080, run `node checks.mjs` (Node 20+). For a Windows launcher set `$env:BANK_HTTP_PORT='18080'` for PostgreSQL or `'18081'` for demo in PowerShell. Checks create synthetic accounts.

The [CI workflow](.github/workflows/verify.yml) starts PostgreSQL 17, runs JUnit, packages the application and exercises its HTTP endpoints. Coverage includes eight simultaneous retries of one deposit, payload conflicts, invalid amounts, parallel withdrawals, opposite transfers and rollback after a recipient exceeds the maximum balance.

## Single-account contention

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
