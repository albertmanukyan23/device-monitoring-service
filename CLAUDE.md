# CLAUDE.md — device-monitoring-service

Act as a **Senior Java Engineer** (Java 25, Spring Boot 4, PostgreSQL). Technical exam project, judged on structure,
correctness, clean code and tests, not feature count. Smallest correct design; no speculative abstractions.

## Domain
- **Device**: name, type, location, attributes, `ACTIVE`/`INACTIVE`, manager (the operator who registered it).
  No delete. Devices send **metrics** with their own key (`X-Device-Key`).
- **Alert rule**: device, metric name, operator (`>`/`<`/`=`), threshold, severity, enabled. CRUD.
- **Alert instance**: opened and closed by evaluation only, read-only via API.
- **Operator**: registers, logs in, gets a JWT; sees and changes only their own devices, rules and alerts.
- **Evaluation**: enabled rule violated + no open alert → open; not violated + open alert → close. Max one OPEN
  alert per rule.

## Invariants (keep them in new code)
- Ownership is filtered in the same query (`...AndManagerId`, `...AndDeviceManagerId`, `ownedBy`); a foreign id
  answers 404 like a missing one. The current user comes from `CurrentUser.id()`.
- Lock order: metric = device `FOR SHARE` → enabled rules `FOR UPDATE` in id order → alerts; deactivation = device
  `FOR UPDATE`; rule update/delete = rule `FOR UPDATE` first. It prevents duplicate OPEN alerts and deadlocks.
- Values are `BigDecimal`/`numeric`; times are `Instant`/UTC. Alerts opened or closed by a metric use its
  `measuredAt`, all other closes use `Clock`. A reading older than the rule's `last_evaluated_at` is stored but not
  evaluated.
- Notifications go through the `notification_outbox` table, written in the metric transaction, sent outside it.

## Architecture
- One Spring Boot app, layered packages under `dev.albertmanukyan.monitoring`: `controller`, `service`, `repository`,
  `model`, `enums`, `dto` (`request`, `response`), `mapper`, `config`, `exception`.
- Controller → Service → Repository. Controllers never see entities. A service uses only its own repository; other
  data goes through the owning service.

## Rule files — read before touching
| Touching                                            | Read first                         |
|-----------------------------------------------------|------------------------------------|
| `src/main/java/**`, `src/test/java/**`              | `.claude/rules/java-and-spring.md` |
| `src/test/**`                                       | `.claude/rules/tests.md`           |
| `src/main/resources/db/migration/**`, entity fields | `.claude/rules/migrations.md`      |

## Commands & done
- `./gradlew build` — compile, Checkstyle and all tests (Docker required for Testcontainers).
- `./gradlew test --tests "*UserControllerTest"` — one class. `./gradlew bootTestRun` — run locally.
- Done = `./gradlew build` passes. Report the exact command and result; never claim tests pass without running them.
