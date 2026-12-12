---
paths:
  - "src/main/resources/db/migration/**"
description: Flyway + PostgreSQL migration rules — plain lowercase SQL, naming, immutability, safe schema changes, entity sync. Read on demand before any schema change.
---

# Migration Rules (Flyway + PostgreSQL)

## Files
- Plain **SQL** migrations only (`.sql`) — no Java-based migrations, no Hibernate DDL.
- Location: `src/main/resources/db/migration/`.
- Name: `V{n}__{snake_case_description}.sql` — e.g. `V7__add_last_seen_at_to_devices.sql`. Next free number.
- One logical change per migration.
- **Never edit an applied migration** — checksum fails. Fix forward with a new `V{n+1}`.
- Hibernate never owns the schema: keep `spring.jpa.hibernate.ddl-auto=validate`.

## SQL style — everything lowercase
- Keywords, types, functions, identifiers all **lowercase**: `create table`, `not null`, `timestamptz`, `now()`.
- Only string literals keep their case: `'OPEN'`, `'CRITICAL'` (must match Java enum names).
- One column per line, aligned; `;` after every statement.
- Each `create table` gets a one-line `--` comment above it saying what the table stores
  (e.g. `-- registered physical devices`). Otherwise `--` only for a non-obvious *why*.

## Schema conventions
- Tables/columns `snake_case`, **plural** table names (`devices`, `metrics`, `alert_rules`, `alert_instances`).
- PK: `id bigserial primary key`, FK columns `bigint`. Entity id: `Long` + `@GeneratedValue(strategy = GenerationType.IDENTITY)`.
- Time: `timestamptz`, with `created_at timestamptz not null default now()`.
- Text: `varchar(255)` by default. A smaller size only when the value is guaranteed short (enum names: `varchar(15)`).
  Long free-text descriptions (e.g. `location`): `text`. Precise numbers: `numeric`.
- Tables are plural, entities singular: `devices` ↔ `@Entity @Table(name = "devices") class Device`.
- Enums: `varchar` + `check` constraint (pairs with `@Enumerated(STRING)`), not PG `enum`.
- Free key-value attributes: `jsonb` (entity: `Map<String, String>` + `@JdbcTypeCode(SqlTypes.JSON)`).
- Name constraints/indexes explicitly: `fk_alert_instances_device`, `idx_alert_instances_device_id_status`, `uq_...`.
- Index every FK column and columns used in `where`/`order by` of hot queries.

## Safe changes (table may already have data)
- New `not null` column → add with `default`, or add nullable → backfill → set `not null`.
- Rename/drop column → expand/contract: add new, migrate code, drop old in a later migration.
- Big tables: `create index concurrently` in its own migration — it cannot run in a transaction.

## Domain essentials
- `alert_instances`: partial unique index on `rule_id` where `status = 'OPEN'` — enforces one open alert per rule under concurrency.
- `alert_instances.rule_id` is nullable with `on delete set null`, so alert history survives rule deletion.
- `metrics` indexed on `(device_id, name, measured_at)`. `alert_rules`: `uq_alert_rules_condition unique (device_id, metric_name, operator, threshold)` — tiered rules on one metric are allowed, identical conditions are not; its index also serves lookups by `(device_id, metric_name)`.

## After a migration
1. Update the `@Entity` to match exactly (names, nullability, types) — `validate` fails the context otherwise.
2. Run `./gradlew test` — Testcontainers applies all migrations to a fresh Postgres, so `contextLoads` proves the schema.
