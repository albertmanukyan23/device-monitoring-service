# README notes

Working notes for the final README and any other task documentation. Everything below was decided during development;
each item says what was chosen and why, so the README can be written from this file without the chat history.

## Running the service

- Java 25, Docker (Testcontainers starts PostgreSQL 18 for tests and for local runs).
- `./gradlew build`: compile, Checkstyle, all tests.
- `./gradlew bootTestRun`: starts the app against a throwaway PostgreSQL 18 container; no environment variables needed
  (the test JWT secret lives in `src/test/resources/config/application.yml`).
- Docker: put `JWT_SECRET=<at least 32 characters>` into `.env` (git-ignored), then
  `./gradlew bootJar && docker compose up --build`: the app on port 8080 and PostgreSQL 18 (not published to the
  host), both with health checks; the app starts only after the database is ready.
- The image packages the jar built by Gradle (`build/libs/app.jar`), it does not compile: CI builds and tests the jar
  once and the image job reuses it. Alpine Temurin 25 JRE, one stage, non-root user (uid 10001), readiness
  `HEALTHCHECK`, heap at 75% of the container memory, exit on `OutOfMemoryError` so the runtime restarts the app.
- CI (`.github/workflows/ci.yml`): Checkstyle → `clean bootJar` → tests (Testcontainers on the runner) → the jar as an
  artifact → `docker build`. Pushing to a registry (ECR) is left as a comment for the team.
- Swagger UI: `/swagger-ui.html`. Health: `/actuator/health` (liveness and readiness probes), `/actuator/info`.
- Against a real database the app needs:

| Variable | Default | Meaning |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/device_monitoring` | JDBC URL |
| `DB_USERNAME`, `DB_PASSWORD` | none | database credentials |
| `JWT_SECRET` | none, at least 32 characters | HS256 signing key for operator tokens |
| `JWT_EXPIRATION` | `1h` | operator token lifetime |
| `DB_POOL_SIZE` | `10` | Hikari pool size |
| `SERVER_PORT` | `8080` | HTTP port |
| `APP_LOG_LEVEL` | `INFO` | log level of `dev.albertmanukyan.monitoring` |
| `SQL_LOG_LEVEL` | `WARN` | set to `DEBUG` to log Hibernate SQL |
| `NOTIFICATION_CHANNEL` | `EMAIL` | `EMAIL`; `SMS` and `PUSH` exist but are not supported yet |
| `NOTIFICATION_FROM` | `alerts@device-monitoring.local` | sender address of notification emails |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | none | SMTP server; without `SPRING_MAIL_HOST` emails are only logged |

- Production-style settings: `ddl-auto: validate` (Flyway owns the schema), `open-in-view: false`, graceful shutdown,
  virtual threads, UTC for JDBC time zone.

## Architecture

- One Spring Boot application, layered packages: `controller`, `service`, `repository`, `model`, `enums`,
  `dto/request`, `dto/response`, `mapper`, `config`, `exception`. The domain (devices, metrics, rules, alerts) is
  small and tightly coupled, so splitting it into microservices would add network calls and consistency problems
  without a benefit. The task explicitly allows one application.
- Controllers validate input and make one service call; services hold the logic and own one repository each; other
  data goes through the owning service. Hand-written mappers, no mapping library. `ArchitectureTest` (ArchUnit)
  enforces the layering, that controllers never touch entities, that mappers are used only by services, and that
  there is no field injection.
- Services are concrete classes. The one interface is `NotificationSender`, a strategy with one implementation per
  delivery channel.
- Where the boundaries would move in production:
  - Identity: operators would log in through an identity provider (Keycloak, Auth0, Azure AD). The service is already
    an OAuth2 resource server, so switching means replacing the local `JwtDecoder` with the provider's `jwk-set-uri`
    and removing the user endpoints.
  - Notifications: the transactional outbox is the seam where a separate notification service would plug in (a relay
    publishes outbox rows to a broker, the notification service sends the emails).

## Security

- Two filter chains. `@Order(1)` covers only `/api/v1/metrics` and accepts a per-device API key; `@Order(2)` covers
  everything else and requires an operator JWT. A device key never opens management APIs, an operator JWT never
  submits metrics (both get 401).
- Operators: register and log in with email and password. BCrypt hashes; password length 8 to 72 (BCrypt ignores bytes
  after 72). Emails are stored lower case. Login answers unknown email and wrong password with the same 401 and
  message, so registered emails are not revealed (response timing still differs slightly; noted as a limitation).
- Operator tokens: HS256 JWT, `sub` = user id, 1 hour. Validation is Spring Security's built-in
  `BearerTokenAuthenticationFilter` (OAuth2 resource server, available since Spring Security 5.1), no custom JWT
  filter. Tokens are stateless: a token stays valid until it expires even if the user is removed. Instant revocation
  would need short tokens with refresh tokens or a deny list.
- Device keys, options considered:

| Option | Used by | For | Against |
|---|---|---|---|
| Device id only | nobody, as security | nothing to build | ids are sequential, anyone can impersonate any device |
| One shared key in configuration | small internal tools | trivial | no identity from the key, one leak exposes the fleet, no per-device revocation |
| **Per-device key in a header (chosen)** | Adafruit IO, ThingSpeak, Datadog agents, GitHub tokens | simple for small devices, identity from the key, one key replaceable | static secret, requires TLS |
| Client credentials exchanged for a short JWT | Azure IoT Hub SAS tokens, service-to-service OAuth2 | short-lived tokens | token endpoint and refresh logic on every device |
| Mutual TLS, certificate per device | AWS IoT Core, Azure IoT Hub X.509 | strongest | needs a certificate authority and certificate lifecycle |
| HMAC-signed requests | AWS SigV4 | replay protection | signing code and clock sync on the device |

- Device key details: generated at registration (`dmk_` + 32 random bytes, Base64URL), returned once in the
  registration response, never readable again. Only the SHA-256 hash is stored (unique column); a fast hash is enough
  for a 256-bit random key and allows an indexed lookup. The `dmk_` prefix makes leaked keys recognisable.
- Device key limitations and next steps: HTTPS is mandatory; a key on a device can be read with physical access
  (separate keys limit the damage); devices that cannot do HTTPS need a gateway, and a gateway sending for several
  devices needs a different model; not done yet: key rotation endpoint, peppered hash (HMAC with a secret kept in a
  KMS), rate limiting.
- Server secrets come from environment variables; in production they would be injected from a secret manager (Vault,
  AWS Secrets Manager, Kubernetes Secrets) without code changes. KMS is not needed for device keys because the server
  never stores them in plain text.
- 401 from the security filters is a `ProblemDetail` too ("Missing or invalid access token" / "... device key"),
  written by one entry point that keeps the standard `WWW-Authenticate` header for bearer tokens.

## Domain decisions

- Values and thresholds are `BigDecimal` / `numeric`; comparison uses `compareTo`, so `80.0` equals `80.00`.
- Devices: create, read, list, update, activate, deactivate; no delete (history must survive). Activate and deactivate
  are idempotent `POST /{id}/<action>` endpoints; status is never part of the update body. Deactivation closes the
  device's open alerts. Metrics from an INACTIVE device get 409.
- Alert rules: a rule's device and metric name are fixed after creation (changing them would make it a different
  rule). Rules may target INACTIVE devices (they can be prepared before activation). Several rules on one metric are
  allowed (tiered thresholds, ranges), but an identical condition (device, metric, operator, threshold) is rejected
  with 409. Metric names are lower snake_case so they match what devices send.
- Disabling a rule closes its open alert (a disabled rule is not evaluated, so the alert would never close).
  Deleting a rule closes its open alert and keeps the alert history with `rule_id = null` (`ON DELETE SET NULL`).
- Evaluation runs synchronously in the metric's transaction. Enabled rule violated and no open alert: open one.
  Not violated and an alert is open: close it. At most one OPEN alert per rule.
- Times: alerts opened or closed by a metric use the metric's `measuredAt`; alerts closed by deactivation or rule
  changes use the server clock. Everything is `Instant` / UTC.
- Late readings: each rule remembers the `measuredAt` of the newest metric evaluated against it
  (`last_evaluated_at`). A reading older than that arrived late; it is stored but does not change alerts. This stops a
  stale normal reading from closing a current alert and keeps `closedAt` after `openedAt`.

## Concurrency

- Lock order, the same everywhere, which prevents deadlocks:
  - metric: device `FOR SHARE`, then its enabled rules for that metric `FOR UPDATE` ordered by id, then alerts;
  - deactivation: device `FOR UPDATE`, then alerts;
  - rule update or delete: the rule `FOR UPDATE` first, then alerts.
- Effects: metrics of one device run in parallel; two metrics for the same rules are serialised, so no duplicate OPEN
  alert; a deactivation waits for metrics being recorded, so none opens an alert after it.
- Backstops: partial unique index on `alert_instances(rule_id) where status = 'OPEN'`; unique rule condition; a
  `DataIntegrityViolationException` from a lost race becomes 409 (only the constraint name is logged, the database
  message may contain user data).
- A test sends 10 parallel violating metrics and expects exactly one OPEN alert; without the rule lock it fails.
- Methods that must run inside the caller's transaction use `Propagation.MANDATORY`.
- New alerts of one metric are stored with one `saveAll`. With `IDENTITY` ids Hibernate still issues one INSERT per
  row; real JDBC batching would need sequence ids and `hibernate.jdbc.batch_size`, not worth it for one to three rules
  per metric.

## API conventions

- `/api/v1`; errors are `ProblemDetail`; validation errors list every invalid field in `errors` (body and query
  parameters alike).
- Ids are `@Positive`; unknown ids give 404 with `"<Resource> with id <n> not found"`.
- Lists take `page` (from 0, default 0) and `size` (1 to 100, default 20), bound to one shared `PageQuery` record, sorted by id, and return `PageResponse`; no client-supplied sort,
  so an unknown sort property can never cause a 500.
- Alerts list filters (`deviceId`, `status`, `severity`) are optional and combinable, built with Spring Data
  Specifications (eight derived methods or a `:param is null or ...` query were the alternatives).
- Swagger: compact (tag, summary, one `@ApiResponse` per status). Public endpoints carry an empty
  `@SecurityRequirements`.

## Logging

- Single-line, parameterized messages that identify things by id only (no emails, names, tokens, keys or bodies).
- ERROR: unexpected exceptions (the only stack trace, answered with a neutral 500) and notifications given up.
  WARN: unknown device key, failed login, token subject without a user, lost race on a unique constraint, metric from
  an inactive device, notification retry, unsupported channel. INFO: user registered or logged in, device registered,
  updated, activated or deactivated (with the number of alerts closed), rule created, updated or deleted, alert opened
  or closed, notification message handled. DEBUG: every metric, late readings skipped, outbox queue and claim counts.
- `APP_LOG_LEVEL=DEBUG` shows the per-metric flow; empty scheduler polls never log.
- The mail health indicator is off, so SMTP problems appear as notification WARN/ERROR lines, not as a failing probe.

## Testing

- Controllers: integration tests (`@SpringBootTest`, MockMvc, Testcontainers PostgreSQL 18), every validation
  constraint covered by parameterized tests, 401/404/409 cases, end-to-end evaluation scenarios including the
  reference scenario from the task (87.3 opens, 75.0 closes).
- Services: plain JUnit + Mockito unit tests. `RuleOperator`: parameterized test without Spring.
- Structure: ArchUnit rules.
- Data: Datafaker, generated per test; request bodies are the real DTO records serialized with Jackson; responses are
  read back into DTOs.
- Critical behaviour was checked by breaking the code on purpose (removing locks, normalisation, status checks) and
  watching the tests fail.

## Device manager

- The operator who registers a device becomes its manager (taken from the token `sub`); device responses include the
  manager (id, name, surname, email), loaded in the same query for lists (`@EntityGraph`, no N+1).
- A token whose subject is not a number gets 401; a token of a user that no longer exists gets 401 on registration.
- The manager owns the device. An operator sees and changes only their own devices and the rules and alerts of those
  devices. Another user's device, rule or alert answers 404, exactly like a missing id, so ids (sequential `bigserial`)
  of other users cannot be probed; 403 would confirm they exist. Lists simply leave foreign items out.
- The current user comes from the token: `CurrentUser.id()` reads the `sub` of the validated JWT, no extra query.
  Ownership is part of the same SQL (`WHERE ... AND manager_id = ?`). Rule update/delete lock the rule row alone and
  check the owner right after, because locking a join would also lock the device row and break the lock order.
- No admin role that sees everything; it would be the next step together with changing the manager.
- The manager cannot be changed yet; the next step would be `PUT /devices/{id}/manager`. Until then notifications keep
  going to the registering operator.

## Notifications (transactional outbox)

- Alerts at or above `notifications.min-severity` (default CRITICAL) write one `notification_outbox` event in the
  same transaction as the alert, so a stored alert always has its notification. The event stores a snapshot of the
  recipient address and a one-line summary, so delivery needs no joins.
- `NotificationDispatcher` runs every `poll-interval` (30 s):
  1. transaction 1 claims up to `batch-size` due events with `FOR UPDATE SKIP LOCKED` and marks them PROCESSING with a
     lease (`locked_until`, 2 min); PROCESSING events whose lease passed belong to a crashed run and are claimed again;
  2. claimed events are grouped into one message (`NotificationMessage`) per (manager, channel), so a manager gets one email listing all new
     alerts instead of one email per alert;
  3. each message is sent outside any transaction;
  4. transaction 2 marks the message's events SENT, or schedules a retry with a growing delay (1, 2, 4 min...), or
     marks them FAILED after `max-attempts` (logged at error level).
- Delivery is at least once: a crash after sending and before marking SENT sends the message again. Exactly once is
  impossible across a database and a mail server; a duplicate CRITICAL email is better than a lost one.
- Several instances are safe without ShedLock: `SKIP LOCKED` hands every event to exactly one instance. With two
  instances a manager may receive two messages in one cycle (each with different alerts, never the same alert twice).
  A strict "one message per manager per period" would need a lock per recipient or ShedLock.
- Channels follow the strategy pattern: `NotificationSender` has one implementation per channel. `NotificationChannel`
  has EMAIL, SMS and PUSH; only EMAIL is implemented. If the configured channel has no sender, the dispatcher logs
  "Channel SMS is not supported yet" and marks the events FAILED at once (retrying cannot help).
- Email goes through `JavaMailSender` (SMTP works with SendGrid, Amazon SES, Mailgun). Without `SPRING_MAIL_HOST` Spring Boot
  creates no mail sender and the email strategy only logs that the email was not sent; no address is logged.
- SMTP timeouts (10 s) stay below the lease, so a slow server does not cause reclaims and extra duplicates.
- The mail health indicator is disabled: an SMTP outage must not take the service out of readiness while
  notifications wait in the outbox.
- In production the outbox is also the seam for a separate notification service: a relay would publish the events to a
  broker instead of sending emails in-process.

## Not done on purpose

- Device key rotation, peppered key hashes, metrics history endpoint, per-device rate limiting, manager
  reassignment, per-user notification channel, SMS and push senders,
  sequence ids for batch inserts.
