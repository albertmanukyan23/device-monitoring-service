# Device Monitoring Service

Backend that receives measurements from physical devices and opens and closes alerts automatically.

## What it does

Operators register devices such as warehouse temperature sensors, greenhouse humidity sensors or server CPU monitors.
Each device sends metrics, a named number taken at a point in time (`temperature = 87.3`). Operators define alert
rules per device, for example "temperature > 80.0 is HIGH". When a metric breaks an enabled rule, the service opens an
alert, and it closes the alert once a later reading is back to normal. Every operator sees and manages only their own
devices, rules and alerts; critical alerts are also emailed to the device's operator.

## Tech stack

| Area      | Technology                                                      |
|-----------|-----------------------------------------------------------------|
| Language  | Java 25                                                         |
| Framework | Spring Boot 4: Web MVC, Data JPA, Security with JWT, Validation |
| Database  | PostgreSQL 18, Flyway migrations                                |
| API docs  | springdoc-openapi (Swagger UI)                                  |
| Build     | Gradle (Kotlin DSL), Checkstyle                                 |
| Tests     | JUnit 5, Mockito, Testcontainers, ArchUnit                      |

## Quick start

Prerequisites: **JDK 25** and a running **Docker**.

### Option 1: zero configuration

Starts the app on a throwaway PostgreSQL container; the data is lost on stop.

```bash
./gradlew bootTestRun
```

### Option 2: Docker Compose

The app and PostgreSQL in containers; the data is kept in a volume.

```bash
echo "JWT_SECRET=$(openssl rand -base64 32)" > .env   # .env is git-ignored
./gradlew bootJar
docker compose up --build
```

### Option 3: your own database

Points the app at any PostgreSQL 18; Flyway creates the schema on startup.

```bash
export DB_URL=jdbc:postgresql://localhost:5432/device_monitoring DB_USERNAME=monitoring DB_PASSWORD=monitoring
export JWT_SECRET=$(openssl rand -base64 32)
./gradlew bootRun
```

Once started:

| What       | URL                                   |
|------------|---------------------------------------|
| API        | http://localhost:8080/api/v1          |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Health     | http://localhost:8080/actuator/health |

## Tests

```bash
./gradlew build
```

The build runs:

- Checkstyle;
- unit tests;
- integration tests against a real PostgreSQL in Testcontainers, so Docker must be running.

CI runs the same build and then builds the Docker image (`.github/workflows/ci.yml`).

## Configuration

| Variable                                                                               | Required | Default                                              |
|----------------------------------------------------------------------------------------|----------|------------------------------------------------------|
| `JWT_SECRET`                                                                           | yes      | none, at least 32 characters                         |
| `DB_USERNAME`, `DB_PASSWORD`                                                           | yes      | none                                                 |
| `DB_URL`                                                                               | no       | `jdbc:postgresql://localhost:5432/device_monitoring` |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | no       | none                                                 |
| `NOTIFICATION_FROM`                                                                    | no       | `alerts@device-monitoring.local`                     |

Without `SPRING_MAIL_HOST` the alert emails are not sent, only written to the log.

## Project layout

```
src/main/java/dev/albertmanukyan/monitoring
├── controller   REST endpoints under /api/v1
├── service      business logic, alert evaluation, notification outbox
├── repository   Spring Data JPA repositories and specifications
├── model        JPA entities
├── enums        domain enums: statuses, operators, severities
├── dto          request and response records
├── mapper       DTO <-> entity mapping
├── config       security, OpenAPI, clock
└── exception    ProblemDetail error handling
src/main/resources/db/migration   Flyway SQL migrations
```

## AI agent setup

| File                                                                   | What it holds                                                                             |
|------------------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| [`CLAUDE.md`](CLAUDE.md)                                               | the entry point: domain, architecture, key decisions, commands and the definition of done |
| [`.claude/rules/java-and-spring.md`](.claude/rules/java-and-spring.md) | Java and Spring Boot conventions: records, validation, transactions, logging, Checkstyle  |
| [`.claude/rules/migrations.md`](.claude/rules/migrations.md)           | Flyway and PostgreSQL rules: naming, lowercase SQL, schema conventions                    |
| [`.claude/rules/tests.md`](.claude/rules/tests.md)                     | how tests are written: API-level integration tests, required scenarios, style             |
| [`.claude/settings.json`](.claude/settings.json)                       | permissions: no access to secrets, no commits or pushes, no destructive commands          |

`CLAUDE.md` is loaded in every session; a rule file is read only when the agent touches the matching code.

## Documentation

Why the project is built this way (monolith, security, dependencies, AWS deployment) is explained in the technical
decisions document: [English](docs/design-decisions-en.md) | [Русский](docs/design-decisions-ru.md).

The API itself is described in Swagger UI (`/swagger-ui.html`).
To try it, import the [Postman collection](docs/postman/device-monitoring.postman_collection.json) and run its folders
in order: it walks through the exam scenario, from registering an operator to an alert that opens and closes.
