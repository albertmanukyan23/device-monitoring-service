---
paths:
  - "src/test/**"
description: How to write tests — API-level, minimal essential scenarios, Testcontainers Postgres, no helpers/reflection, test-first. Read before adding or changing any test.
---

# Test Rules

## Scope — behaviour, not every branch
- Prefer **API-level tests**: `@SpringBootTest` + `@AutoConfigureMockMvc` + `@Import(TestcontainersConfiguration.class)`
  (test package `config/`) against real Postgres 18.
- Only **essential scenarios**: happy path + the boundary/error case the task is about. No exhaustive matrices.
- Controllers: integration tests only (MockMvc + real Postgres), in `controller/<Name>ControllerTest`.
- Unit tests (JUnit + Mockito, no Spring) only for `service/` classes; mock collaborators, never the class under test.
  No direct tests for mappers, config, entities or DTOs — they are covered through the API.
- Structure rules live in `ArchitectureTest` (ArchUnit); a new layering rule goes there.
- Pure logic with no Spring/DB (parsers, calculators) → plain JUnit test, no context.
- `@DataJpaTest` only for non-trivial custom queries.

## Must-have scenarios (exam)
- Reference scenario end-to-end: 87.3 > 80.0 opens alert → 75.0 closes it.
- Violation while alert already open → still exactly one OPEN alert.
- Disabled rule → no alert. Rule for another metric name → no alert.
- Each operator: `GREATER_THAN`, `LESS_THAN`, `EQUALS` (incl. `80.0` equals `80.00`) — a `@ParameterizedTest` on `RuleOperator`, no Spring.
- Metric for INACTIVE device → 409. Unknown device → 404. Invalid request body → 400.
- Device CRUD + deactivate; alert-rule CRUD — one happy path each.

## Validation tests
- Every request DTO constraint is tested via MockMvc → 400 and the invalid field named in the `ProblemDetail` body.
- One `@ParameterizedTest` per endpoint for invalid bodies (`@MethodSource` with blank name, null type, too-long text,
  null value, future timestamp …) — not one test method per field.
- Also cover: malformed JSON → 400, invalid enum value → 400, non-numeric id in path → 400.
- Assert nothing was persisted after a rejected request.

## Style
- Read 1–2 neighbouring tests first and copy their shape.
- Name: `methodOrEndpoint_condition_expectedResult` or a `@DisplayName` sentence.
- Structure: given / when / then, separated by blank lines — no comments restating it.
- Fixtures inline in the test via the repository (`deviceRepository.save(...)`), only fields the case needs.
- Test data comes from Datafaker (`net.datafaker.Faker`), generated per test into local variables; no shared
  name/email/password constants. Assertions compare against those variables.
- Request bodies are the real request DTO records serialized with the autowired `JsonMapper`; success responses are
  read back into the response DTO records. Hand-written JSON only for malformed-input cases. `ProblemDetail` error
  bodies and must-not-exist fields are checked with `jsonPath`.
- Assert concrete values per field (response DTO fields, AssertJ `assertThat` for DB state).
- Expected error messages come from `ErrorMessages` (`ErrorMessages.USER_EMAIL_ALREADY_EXISTS.formatted(email)`), never
  copied as literals. The same for other API-contract constants that production already defines:
  header names (`SecurityConfig.DEVICE_KEY_HEADER`) and formats (`DeviceKeyService.KEY_PREFIX`).
  Exception assertions check both type and message. Any other literal repeated within one test
  class becomes a `private static final` constant; single-use stays inline.
- Isolate data: clean tables in `@BeforeEach` in FK order (alerts → metrics → rules → devices → users); never rely on
  test order.
- Invalid-input providers: field names are `private static final` constants (`NAME_FIELD = "name"`), shared values
  like `BLANK = " "` too; invalid values are named locals (`tooLongText`, `tooShortPassword`, `malformedEmail`),
  never inline literals in `Arguments.of(...)`.
- URLs are `private static final` constants holding the full path as a plain string
  (`ACTIVATE_URL = "/api/v1/devices/{id}/activate"`); no `+` between URL parts, neither in constants nor in tests.
- Endpoint × id matrices use `@MethodSource` with `HttpMethod` and URL constants, not `@CsvSource` strings.
- `BigDecimal.setScale` always gets a `RoundingMode` (`UNNECESSARY` when widening the scale).
- Protected endpoints are called with a `jwt()` post-processor (spring-security-test); each controller test has one
  `..._withoutToken_returns401` case. `jwt()` bypasses the filter chain, so "operator token on a device endpoint"
  uses a real token from `JwtEncoder` in the `Authorization` header.
- Device endpoints: save the device with `deviceKeyService.hash(key)` and send `header(DEVICE_KEY_HEADER, key)`.
- Devices need a saved manager (`saveManager()`) and a key (`device.issueApiKey(hash)`). Operator requests need a token
  whose `sub` is a saved user's id: `@BeforeEach` saves `currentUser`, fixtures belong to it and requests use
  `.with(ownerToken())` (`jwt().jwt(token -> token.subject(currentUser.getId().toString()))`), never bare `jwt()`.
  Ownership is tested with a resource of another saved user → 404 and unchanged; lists show only own items.
  Service unit tests mock `CurrentUser`.
- Evaluation scenarios run end to end through `POST /metrics` and assert alerts via `AlertInstanceRepository`;
  concurrency is checked with parallel requests (virtual threads + `CountDownLatch`), never `Thread.sleep`.
- The notification scheduler never fires in tests (test `application.yml` sets `notifications.poll-interval: PT24H`,
  `bootTestRun` sets it back to 30 s); tests call
  `NotificationDispatcher.dispatch()` directly. `JavaMailSender` is replaced with `@MockitoBean`. Clean-up starts with
  `notification_outbox`. Native locking queries get an integration test against PostgreSQL.
- Unknown ids: a random id far above anything the test created (`numberBetween(1_000_000L, 2_000_000L)`).

## Forbidden
- `ReflectionTestUtils`, private field access, mocking the code under test.
- Helper/builder classes between tests. Tiny shared setup goes at the top of the class.
- `Thread.sleep` — use Awaitility if async.
- `@DirtiesContext` without a real reason (slow).

## Verification (test-first)
1. Write the test, run it on unchanged code — confirm it fails for the expected reason.
2. Implement; rerun the touched class plus related ones: `./gradlew test --tests "*DeviceControllerTest"`.
3. Full `./gradlew build` before saying done. Report the commands and results.
