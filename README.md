# QuotaBox

A Java 21 / Spring Boot / JDBC / H2 portfolio demo for consuming integer service credits. Includes a small HTML/CSS/JavaScript interface. All accounts are fictional demo accounts.

## Build and run

Install JDK 21 and Maven 3.9+. From this directory:

```sh
mvn verify
java -jar target/quotabox-0.1.0.jar
```

Open http://127.0.0.1:8095. Create an account with 10 credits, consume 3, and repeat the last request. Balance stays 7 and history has one entry. Reloading clears the browser selection, while accounts remain in the file database under data/. Use the API and the saved account ID to retrieve them after restart. Stop with Ctrl+C.

STS: File > Import > Maven > Existing Maven Projects, select this folder, configure JDK 21, then run QuotaBox as a Java application.

## API

- POST /api/accounts with {"name":"Demo","credits":10} creates an account (201).
- GET /api/accounts/{id} returns its current balance (200).
- POST /api/accounts/{id}/uses with {"requestId":"a UUID","units":3} consumes credits (200).
- GET /api/accounts/{id}/uses returns receipts in insertion order (200).

Invalid input returns 400, missing accounts 404, and insufficient credits or changed retry payloads 409. Credits and units must be JSON integers within the documented 0–1000000 initial / 1–1000000 usage ranges.

## Consistency

A transactional service locks the account row before checking request IDs and balance. Balance changes and receipt insertion commit together. Identical successful retries return the original receipt, including its historical balanceAfter. That value can differ from today's account balance. Request IDs are scoped to an account. Failed attempts are not saved, and may succeed later if circumstances change. There is no top-up endpoint in this version.

The SQL schema constrains nonnegative balances, enforces account references and unique request IDs. Five real HTTP/H2 integration tests cover competing requests, repeated requests, invalid input and unchanged state after rejection.

## Limits

Local demo bound to 127.0.0.1. No authentication, cloud deployment, multi-currency money, distributed performance claim or production readiness claim. The browser keeps only its current account and latest request in page memory. Account creation has no retry deduplication. History is unpaginated. Schema creation is suitable for this initial schema; later changes need explicit migration scripts. The H2 row-lock behavior is tested here; a database migration requires rerunning concurrency checks.

## Project scope

This is an AI-assisted portfolio project for local use with sample data.
