---
paths:
  - "src/main/java/**"
  - "src/test/java/**"
description: Java 25 idioms, Checkstyle compliance, Spring/JPA/Lombok conventions, error handling. Read on demand before editing Java.
---

# Java & Spring Rules (Java 25)

## Modern Java — use it
- **Records** for DTOs, value objects, query projections. Validation annotations on record components.
- **`var`** for locals when the type is obvious from the right side.
- **Switch expressions** + **pattern matching** (`instanceof Type t`, `case Type t ->`, record patterns).
- **Sealed interfaces** for closed hierarchies (e.g. device states/events) — enables exhaustive `switch`.
- **Text blocks** for multi-line SQL/JSON.
- `Stream.toList()`, `List.of()`/`Map.of()`, `getFirst()`/`getLast()` (sequenced collections).
- **Unnamed variables** `_` for unused lambda params / catch vars / pattern parts (`catch (NumberFormatException _)`).
- **Flexible constructor bodies** — validate arguments before `super(...)`/`this(...)`.
- **Virtual threads** for blocking IO concurrency (`spring.threads.virtual.enabled=true`); never pool them.
- **`ScopedValue`** over `ThreadLocal` for request-scoped context.
- No preview features (no `--enable-preview`).

## Nulls & immutability
- Return `Optional<T>` for a maybe-absent single value; never `null` from public methods.
- Return empty collections, never `null`.
- `final` fields; constructor injection only (`@RequiredArgsConstructor`), never field `@Autowired`.

## Spring
- `@Transactional` on service methods (`readOnly = true` for reads), not on controllers/repositories.
- Controllers: `@Valid` request body, delegate to one service call, return `ResponseEntity<ResponseDto>`. No business
  logic and no entities in controllers (enforced by `ArchitectureTest`); services map via `mapper/`.
- Errors: throw general reusable exceptions (`ConflictException`, `UnauthorizedException`, …) with texts from
  `ErrorMessages`; map to HTTP in one `@RestControllerAdvice` returning `ProblemDetail`. Add a new exception only when
  no existing one fits.
- Config via `@ConfigurationProperties` records, not scattered `@Value`.

## DTO validation
- Request and response DTOs are separate records, never shared: `dto/request/CreateDeviceRequest`,
  `dto/response/DeviceResponse`.
- Request DTOs are records with Bean Validation on components: `@NotBlank` + `@Size(max)` for strings,
  `@NotNull` for required enums/numbers/timestamps, `@PastOrPresent` for metric timestamps, `@Valid` on nested objects.
- Constraints mirror DB column limits (`varchar(n)` ↔ `@Size(max = n)`).
- Ids are always `@Positive`: `@PathVariable @Positive Long id`, id query params and id fields in request bodies.
- Path/query params: constraint annotations directly on the parameters (`@Min(0) int page`, `@Min(1) @Max(100) int size`);
  Spring MVC's built-in method validation turns violations into 400 with `errors`. Never put `@Validated` on a
  controller — it switches to AOP validation and violations become 500.
- Lists take one `@Valid @ParameterObject PageQuery` (page from 0, size 1 to 100, defaults 0 and 20, one place for
  all lists), sort by id and return `PageResponse<T>`; no client-supplied `sort`.
- Lifecycle changes are dedicated `POST /{id}/<action>` endpoints (`/activate`, `/deactivate`), idempotent; status is
  never part of an update body.
- Validation errors → 400 `ProblemDetail` listing each invalid field and message (handled once in the advice).
- Business rules (device INACTIVE, rule belongs to device) live in services, not in annotations.

## Swagger / OpenAPI (springdoc)
- Compact format, same for every controller (see `UserController`): one `@Tag(name, description)` per controller,
  `@Operation(summary = "...")` per endpoint, and `@ApiResponses({...})` with one `@ApiResponse(responseCode,
  description)` per status the endpoint returns. Descriptions are a few words; no `content`/schema blocks.
- Public endpoints carry `@SecurityRequirements` (empty) so Swagger does not attach the bearer token; keep this in
  sync with `permitAll` paths in `SecurityConfig`.
- `@Schema(description, example)` only on fields whose meaning or format isn't obvious (e.g. `attributes`, `measuredAt`).
- Global API info (title, version) in one `OpenAPI` bean in a `config/` package — no annotations on the application class.
- Never expose entities in the spec — only DTO records.

## JPA & Lombok
- Entities: `@Getter`, `@Setter` only where needed, `@NoArgsConstructor(access = PROTECTED)`. **No `@Data`** on entities.
- `equals/hashCode` on entities: by id, null-safe — or not overridden at all.
- Entity classes are singular, tables plural — always set `@Table(name = "devices")` explicitly.
- Associations `LAZY` by default. Enums as `@Enumerated(STRING)`.
- Time: `Instant` / `OffsetDateTime` (UTC), never `java.util.Date`.

## Domain essentials
- DTO ↔ entity mapping lives in hand-written `@Component` mappers in `mapper/` (`UserMapper`) — no mapping libraries.
- Device keys: only `DeviceKeyService.hash(key)` is stored, the plain key appears once in `RegisteredDeviceResponse`
  and never in logs; the key filter is built inside `SecurityConfig`, never declared as a bean.
- Pessimistic locks (`@Lock` on repository methods named `find…ForUpdate…`/`find…ForShare…`) follow the lock order in
  CLAUDE.md; methods that must run inside a caller's transaction use `@Transactional(propagation = MANDATORY)`.
- Deleting an entity that loaded entities still reference: clear the reference in memory first (`detachRule()`),
  mirroring the database `ON DELETE SET NULL`, or Hibernate refuses to flush.
- `RuleOperator` enum owns the comparison (`isViolated(value, threshold)`) via `BigDecimal.compareTo` in an exhaustive switch — never `equals` (scale-sensitive) and no `if/else` chains in services.

## Checkstyle — code must pass it
- Write all Java to pass `config/checkstyle/checkstyle.xml`; `./gradlew check` fails on any violation.
- Lines ≤ 120 chars; tab indentation; final newline; one statement per line; braces on every `if`/loop.
- Exactly one blank line between methods/constructors/types; never two blank lines in a row.
- Methods ≤ 5 params and ≤ 50 lines — split or introduce a parameter record instead.
- No wildcard, unused or redundant imports; standard declaration and modifier order.
- Never suppress a check to make the build pass — fix the code.

## Logging
- `@Slf4j` in services, the device key filter and the exception handler; controllers, mappers and repositories do
  not log. Log once, where the change happens, after it is applied; a method that rethrows does not log.
- One parameterized line per event, ids only: never emails, names, passwords, tokens, device keys or request bodies.
  Stack traces only in the unexpected-error handler.
- ERROR: needs a person (unexpected exception, notification given up). WARN: handled but abnormal (security
  rejection, lost race, delivery retry, unsupported channel, metric from inactive device). INFO: state changes
  (created, updated, deleted, activated, deactivated, alert opened or closed, notification message handled). DEBUG: per-metric flow
  and outbox claims. No log on empty scheduler polls.

## Style
- Follow the file’s existing indentation and formatting. Use tabs in new Java files.
- In new classes, group declarations in this order: constants, fields, constructors, public methods, then private helpers. Preserve the existing layout when making focused changes.
- Visibility: `private` for every field, constant and method used only inside its class. Package-private only where a
  framework calls the member and forbids `private`: `@Bean` methods, `@ExceptionHandler` methods, JUnit test classes,
  test and lifecycle methods. `public` only for API used from other packages.
