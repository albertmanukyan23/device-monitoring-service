---
paths:
  - "src/main/java/**"
  - "src/test/java/**"
description: Project conventions for Java and Spring code — DTOs, errors, transactions, locking, logging, visibility, Checkstyle. Read before editing Java.
---

# Java & Spring Rules

## DTOs and mapping
- Request and response DTOs are separate records in `dto/request` and `dto/response`; entities never leave services.
- Every request DTO is validated with Bean Validation; limits mirror the DB columns (`varchar(n)` ↔ `@Size(max = n)`).
  Ids are `@Positive`. Lists take one `@Valid @ParameterObject PageQuery`, sorted by id via `PageQuery.toPageable()`.
- Lifecycle changes are `POST /{id}/<action>` endpoints (`/activate`, `/deactivate`); status is never in an update body.
- Mapping is hand-written in `@Component` mappers in `mapper/`, used only by services.
- Never put `@Validated` on a controller: built-in method validation already turns violations into 400.

## Errors
- Throw the general exceptions from `exception/` (`ConflictException`, `UnauthorizedException`, …) with texts from
  `ErrorMessages`; one `@RestControllerAdvice` maps them to `ProblemDetail`. Add a new exception only when none fits.

## Transactions and locking
- `@Transactional` on service methods only (`readOnly = true` for reads). Methods that must run inside the caller's
  transaction use `Propagation.MANDATORY`.
- Pessimistic locks are `@Lock` repository methods named `find…ForUpdate…` / `find…ForShare…` and follow the lock order
  in CLAUDE.md.
- No DB queries in loops: bulk-load.

## Entities
- `@Getter`, setters only where needed, `@NoArgsConstructor(access = PROTECTED)`, no `@Data`. Explicit
  `@Table(name = "...")`, `LAZY` associations, `@Enumerated(STRING)`.
- `RuleOperator.isViolated` compares with `BigDecimal.compareTo`, never `equals`.

## Logging
- `@Slf4j` in services, the device key filter and the exception handler only. Log once, after the change; a method
  that rethrows does not log.
- One parameterized line per event with ids only: never emails, names, passwords, tokens, device keys or bodies.
- ERROR needs a person, WARN is handled but abnormal, INFO is a state change, DEBUG is per-metric flow.

## Style
- Comments explain why, never what. No magic values, no dead or commented-out code.
- Visibility: `private` when used only in the class; package-private only where a framework needs it (`@Bean`,
  `@ExceptionHandler`, tests); `public` only for API used from other packages.
- Constructor injection only (`@RequiredArgsConstructor`), `final` fields.
- Swagger: one `@Tag` per controller, `@Operation(summary)` and one `@ApiResponse` per returned status.

## Checkstyle (`./gradlew check` fails on any violation)
- Tabs, lines ≤ 120 characters, braces on every `if`/loop, one blank line between members.
- Methods ≤ 5 parameters and ≤ 50 lines. No wildcard or unused imports. Never suppress a check.
