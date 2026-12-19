# FD Service — Fixed Deposit creation with safe retries

A stateless Spring Boot 3 service (Java 17+) that opens fixed deposits through a bank API so that
**retries never create a duplicate FD, timeouts never lose a result, and logs never contain customer data**.
A small fake bank lives in the same app under `/fake-bank` and is called over real HTTP.

## Run

```bash
mvn spring-boot:run          # starts on http://localhost:8080
mvn test                     # runs all tests (~15 s, they start the real app on a free port)
```

Everything tunable is in `src/main/resources/application.yml`
(`bank.base-url`, `bank.connect-timeout`, `bank.read-timeout` = 2s, `bank.circuit-breaker.*`,
`deposit.min-amount` = 10, `fake-bank.slow-delay` = 5s).

## Sample calls

**Scenario 1: valid request → 200 SUCCESS**
```bash
curl -i -X POST localhost:8080/v1/deposits \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-1' -H 'X-Client-Id: novio' \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":25000,"tenureMonths":12}'
```

**Scenario 4: slow bank (amount 999) → 202 PENDING after ~2s**
```bash
curl -i -X POST localhost:8080/v1/deposits \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-slow' -H 'X-Client-Id: novio' \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":999,"tenureMonths":12}'
```

**Scenario 5: retry with the SAME key → 200 SUCCESS, no second FD**
```bash
curl -i -X POST localhost:8080/v1/deposits \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-slow' -H 'X-Client-Id: novio' \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":999,"tenureMonths":12}'
```

Check by reference (use the `transactionRef` from the response):
```bash
curl -i localhost:8080/v1/deposits/FD<18 hex chars>
```

Circuit breaker state (bonus): `curl localhost:8080/actuator/bankcircuitbreaker`

## Design

```
controller  →  service  →  connector  →  RestClient (JDK HttpClient)  →  /fake-bank
 (HTTP,        (flow:        (bank HTTP details,                         (own package,
  validation)   check, then    retry rules,                                in-memory ledger)
                create)        exceptions)
```

* **Stateless.** `transactionRef = "FD" + first 18 hex chars of UUIDv3("<X-Client-Id>:<Idempotency-Key>")`
  (20 chars). Same caller + key → same reference, so the bank's ledger is the only memory we need.
* **Every request, first or retry, does the same thing:** ask the bank's status API for the reference.
  Found → return it (create is not called). Not found → call create **once**.
* **Create is never retried.** A read timeout on create returns `202 PENDING` with the `transactionRef`;
  the caller retries the same request (or `GET`s the reference) and the status check tells the truth.
  The status read is retried once on a connection failure only (not on timeouts).
* **Circuit breaker (Resilience4j).** Opens after 5 failed bank interactions in a row (503 / timeout /
  unreachable) for 30s; while open, requests get `503 BANK_UNAVAILABLE` (SOFT) without touching the bank.
* **Errors** all use one shape; `rejectType` is `SOFT` (retry may help) or `HARD` (it won't).
* **Logging**: one line per `/v1` request: `transactionRef=… outcome=… httpStatus=… durationMs=…`.
  No bodies, no headers, no account numbers; accounts are masked to the last 4 digits everywhere
  (`CreateDepositRequest.toString()` is masked too, as a safety net).

### Walkthrough: scenarios 4 and 5

**Scenario 4: amount 999, first attempt**
1. Controller validates headers + body (fine).
2. Service derives `ref = FD…` from `novio:demo-slow`.
3. Connector `GET /fake-bank/transactions/{ref}` → `404 NOT_FOUND`: the bank has never seen it.
4. Connector `POST /fake-bank/fd`. The fake bank **records the FD as SUCCESS first**, then sleeps 5s.
5. After 2s our read timeout fires → connector throws `BankCreateTimeoutException` ("outcome unknown").
   It is **not retried**. It counts as one failure for the circuit breaker.
6. Service answers `202 {status: PENDING, transactionRef: ref, maskedSourceAccount: XXXXXXXX7890}`.

**Scenario 5: same key again**
1. Same `ref` is derived (deterministic), with no stored state needed.
2. Connector `GET /fake-bank/transactions/{ref}` → `200 SUCCESS` with the FD number (it was recorded in step 4 above).
3. Service returns `200 SUCCESS` and **never calls create**. One FD exists in total.

## Assumptions

* `GET /v1/deposits/{ref}` returns `maskedSourceAccount: null`: the bank's status response doesn't include
  the account and this service stores nothing. `POST` responses do include it (taken from the request).
* A `FAILED` business result (e.g. insufficient funds) is returned as **HTTP 200** with `status: FAILED`
  (as in scenario 3); `reasonCode` carries the bank's reason.
* If the **status check** (not the create) times out or the bank is unreachable, nothing that moves money was
  sent, so the answer is `503 BANK_UNAVAILABLE` (SOFT), not `PENDING`.
* If the create call breaks *after* the request was sent (e.g. connection reset), the outcome is unknown, so it is
  treated like a timeout (`PENDING`). If the TCP connection was never established, it is `503`.
* The breaker counts one **whole bank interaction** (status check + create) as one call. Counting each HTTP
  call separately would let the successful "404 not found" status check before every create reset the
  failure streak, so the breaker would never open while the bank is down.
* The bank answering `FAILED`, `404` or `409` is a healthy answer and does not count as a breaker failure.
* Validation error messages never echo the submitted value. The minimum amount comes from `deposit.min-amount`.
* A status the bank returns that we don't recognise is reported as `PENDING` (not final).
* Idempotency is per `(X-Client-Id, Idempotency-Key)`. Reusing a key with a *different* body returns the first
  result. Detecting that would need the original request stored, which this stateless design avoids.

## Bonus notes

**Two requests with the same key at exactly the same time?**
Both derive the same `ref`, both see `404` from the status API, and both call create. The fake bank records the
reference atomically (`putIfAbsent`), so exactly one wins and the other gets `409 DUPLICATE_TRANSACTION`. The
service treats a 409 as "someone else already did it", asks the status API again, and returns the real result
(or `PENDING` if it still can't see it). So no duplicate FD is possible *as long as the real bank enforces
uniqueness on `transactionRef` atomically*, which is the one thing this design relies on. Without that, we
would need a lock or a shared store keyed by `ref` in our service, and it would no longer be stateless.

**Status read retried once, create never retried:** see `BankConnectorRetryTest`.
**Breaker on Actuator:** `/actuator/bankcircuitbreaker`.

## Tests

`DepositScenariosTest` has one test per row of the scenario table (plus a few extras). It starts the real
application and calls the fake bank over HTTP. Timeouts are shortened there (bank read timeout 1s, slow bank 3s).
`BankConnectorRetryTest`, `UnitTests` cover retry rules, reference generation, masking and validation.
