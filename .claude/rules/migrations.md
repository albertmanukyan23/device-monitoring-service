---
paths:
  - "src/main/resources/db/migration/**"
description: Flyway + PostgreSQL migration rules — lowercase SQL, naming, schema conventions, entity sync. Read before any schema change.
---

# Migration Rules

## Files
- Plain SQL in `src/main/resources/db/migration/`, named `V{n}__{snake_case_description}.sql`, one logical change each.
- Hibernate never owns the schema: `ddl-auto: validate`. After a change, update the entity to match exactly.

## SQL style — everything lowercase
- Keywords, types, functions and identifiers are lowercase: `create table`, `not null`, `timestamptz`, `now()`.
- Only string literals keep their case: `'OPEN'`, `'CRITICAL'` (they must match the Java enum names).
- One column per line, aligned; `;` after every statement.
- Each `create table` has a one-line `--` comment saying what it stores; other comments only for a non-obvious why.

## Schema conventions
- Plural `snake_case` tables, `id bigserial primary key`, FK columns `bigint`.
- Time: `timestamptz`, with `created_at timestamptz not null default now()`.
- Text `varchar(255)` by default, long free text `text`, numbers `numeric`, attributes `jsonb`.
- Enums: `varchar(50)` + a `check` constraint, never a PG `enum`.
- Name every constraint and index (`fk_…`, `uq_…`, `ck_…`, `idx_…`); index every FK and hot `where` column.
- Key constraints: one OPEN alert per rule (partial unique index), unique rule condition, `rule_id` on alerts is
  `on delete set null` so history survives.
