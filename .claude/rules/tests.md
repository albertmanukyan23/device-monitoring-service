---
paths:
  - "src/test/**"
description: How tests are written here — API-level integration tests on real Postgres, required scenarios, data and style rules. Read before adding or changing any test.
---

# Test Rules

## Scope
- Prefer API-level tests: they extend `config/IntegrationTest` (Spring Boot + MockMvc + Testcontainers Postgres) with
  the repositories, `FAKER`, the fixtures `saveManager()`, `newDevice(User)`, `saveDevice(User)`, `unknownId()` and the
  table clean-up.
- Essential scenarios only: the happy path and the error case the task is about.
- Unit tests (JUnit + Mockito, no Spring) only for logic the API cannot observe. Mappers get plain JUnit tests.
  Layering rules live in `ArchitectureTest`.

## Must-have scenarios
- Reference scenario: 87.3 > 80.0 opens an alert, 75.0 closes it.
- A repeated violation keeps exactly one OPEN alert; a disabled rule or another metric name opens none.
- Every `RuleOperator`, incl. `80.0` equals `80.00`.
- INACTIVE device → 409, unknown device → 404, invalid body → 400. One happy path per CRUD endpoint.
- Every request DTO constraint: one `@ParameterizedTest` per endpoint → 400 naming the field, and nothing persisted.

## Data and style
- Given / when / then separated by blank lines. Name: `methodOrEndpoint_condition_expectedResult`.
- Test data from Datafaker in local variables; request bodies are the real DTO records serialized with `JsonMapper`.
- Error texts and contract constants come from production (`ErrorMessages`, `DEVICE_KEY_HEADER`), never literals.
- URLs and repeated field names are `private static final` constants.
- Operator requests use `.with(ownerToken())` for the saved `currentUser`; ownership is tested with another user's
  resource → 404 and unchanged. Device requests send `X-Device-Key` with a key whose hash is saved on the device.
- Concurrency is tested with parallel requests (virtual threads + `CountDownLatch`).
- The notification scheduler never fires in tests (`IntegrationTest` sets `notifications.poll-interval=PT24H`); tests
  call `NotificationDispatcher.dispatch()` directly and mock `JavaMailSender` with `@MockitoBean`.

## Forbidden
- `ReflectionTestUtils`, mocking the class under test, `Thread.sleep`, needless `@DirtiesContext`.
- Helper classes between tests other than `IntegrationTest`.

## Verification
Write the test first and see it fail for the right reason, then implement and run `./gradlew build`.
