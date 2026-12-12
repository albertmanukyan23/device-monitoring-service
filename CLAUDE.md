# CLAUDE.md — device-monitoring-service

Act as a **Senior Java Engineer** (Java 25, Spring Boot, PostgreSQL). Technical exam project — judged on
**structure, correctness, clean code and tests**, not feature count. Smallest correct design; no speculative abstractions.

## What the service does
Backend for managing physical devices (warehouse temperature sensors, greenhouse humidity sensors, server CPU monitors).
Devices send **metrics**; operators configure **alert rules**; the system **opens/closes alerts automatically**.

## Domain
- **Device** — name, type, location, key-value attributes, `ACTIVE`/`INACTIVE`, manager (the operator who
  registered it, taken from the token; not changeable yet). Create, read, update, activate, deactivate (no delete).
  The manager owns the device: an operator sees and changes only their own devices and their rules and alerts;
  anything else answers 404 like a missing id. Services get the user from `CurrentUser.id()` (token `sub`) and
  filter by owner in the same query (`...AndManagerId`, `...AndDeviceManagerId`, `ownedBy`).
- **Metric** — device, name, numeric value, timestamp. Received via API, then evaluated.
- **Alert rule** — device, metric name, operator (`>`/`<`/`=`), threshold, severity, enabled. CRUD.
- **Alert instance** — opened/closed by evaluation only; read-only via API.
- **User (operator)** — name, surname, email (unique, stored lower case), BCrypt password hash. Registers and logs in
  to get a JWT for the management APIs.

## Evaluation
Enabled rule violated + no open alert → open. Not violated + open alert → close. Max one OPEN alert per rule.

## Architecture (short)
- **One Spring Boot app** — small, tightly coupled domain; microservices add cost without benefit.
- Stack: Java 25, Spring Boot 4 (Web MVC, Data JPA, Validation, Actuator, Security + OAuth2 resource server for JWT),
  springdoc-openapi (Swagger UI), PostgreSQL 18, Flyway, Lombok, Gradle Kotlin DSL.
  Tests: JUnit 5, Mockito, Testcontainers, ArchUnit, Datafaker.
- Layered packages under `dev.albertmanukyan.monitoring`: `model/` (JPA entities), `enums/` (domain enums),
  `repository/` (+ `specification/`), `service/`, `controller/`, `dto/request/` and `dto/response/` (separate request
  and response records, `PageQuery` for lists), `dto/notification/` (internal notification message), `mapper/`
  (hand-written DTO ↔ entity mappers), `config/` (security, OpenAPI, clock; `properties/` holds the
  `@ConfigurationProperties` records),
  `exception/` (general reusable exceptions, `ErrorMessages`, `@RestControllerAdvice` → `ProblemDetail`).
- Controller → Service → Repository. Controllers never return entities. A service uses only its own repository;
  other data goes through the owning service.
- API under `/api/v1`: `/users/register`, `/users/login` (public); `/devices` (+ `/{id}/activate`,
  `/{id}/deactivate`), `/alert-rules`, `/alerts` (read-only) for operators; `POST /metrics` for devices.
  Errors: 400 validation, 401 bad credentials or missing/invalid token or key, 404 not found,
  409 conflict (email taken, duplicate rule condition, metric for INACTIVE device).
- Security, two filter chains (`SecurityConfig`): `@Order(1)` `/api/v1/metrics` accepts only a per-device key in
  `X-Device-Key` (SHA-256 hash stored, plain key shown once at registration); `@Order(2)`
  everything else requires an operator JWT (HS256, secret from `JWT_SECRET`) except register/login, Swagger and
  `actuator/health|info`. A device key never opens management APIs, an operator JWT never submits metrics.
- Concurrency: metric recording takes the device `FOR SHARE`, then its enabled rules `FOR UPDATE` in id order, then
  alerts; deactivation takes the device `FOR UPDATE`; rule update/delete take the rule `FOR UPDATE` first. Keep this
  lock order in new code, it is what prevents duplicate OPEN alerts and deadlocks.
- Notifications: alerts at or above `notifications.min-severity` write a `notification_outbox` row in the metric
  transaction; `NotificationDispatcher` claims due rows (`FOR UPDATE SKIP LOCKED`, PROCESSING + lease), groups them
  into one `NotificationMessage` per (manager, channel) and sends it outside any transaction through the
  `NotificationSender` strategy (only EMAIL exists; other channels are logged as not supported and marked FAILED).
  Delivery is at least once.
- Every request DTO is validated; every validation rule has a test. API documented in Swagger UI (`/swagger-ui.html`).
- Decisions: values `BigDecimal`/`NUMERIC` (reliable `EQUALS`); evaluation synchronous in the metric's transaction;
  deactivating a device, disabling or deleting a rule closes its open alerts (at `Clock` time); alerts opened or
  closed by a metric use its `measuredAt`; a reading older than a rule's `last_evaluated_at` arrived late and is
  stored but not evaluated against that rule; times are `Instant`/UTC.

## Common principles
- Clean code: intent-revealing names, small methods, early returns, no magic values, no dead/commented-out code.
- Comments explain **why**, never **what**. Log with SLF4J; log or rethrow, not both.
- No DB queries in loops — bulk-load. Avoid N+1. Paginate lists.
- Validate input at the boundary (`@Valid`). No hardcoded secrets. Never log PII/tokens.

## Rule files — read on demand
<!-- NOT loaded at session start. Before touching a matching path, Read that rule file once. -->
| Touching…                                             | Read first                    |
|-------------------------------------------------------|-------------------------------|
| `src/main/java/**`, `src/test/java/**`                | `.claude/rules/java-and-spring.md` |
| `src/test/**` (adding/changing any test)              | `.claude/rules/tests.md`      |
| `src/main/resources/db/migration/**`, entity fields   | `.claude/rules/migrations.md` |

<!-- New feature usually needs all three, in order: migrations.md → java-and-spring.md → tests.md -->

## Commands & done
- `./gradlew checkstyleMain checkstyleTest` — style check (also part of `check`/`build`).
- `./gradlew build` — compile + checkstyle + tests (Docker required, Testcontainers Postgres).
- `./gradlew bootJar && docker compose up --build` — run in Docker (`JWT_SECRET` in a git-ignored `.env`).
- `./gradlew test --tests "*UserControllerTest"` — one class. `./gradlew bootTestRun` — run locally.
- Done = `./gradlew build` passes, including Checkstyle. Report the exact command and result; never claim tests pass without running them.
