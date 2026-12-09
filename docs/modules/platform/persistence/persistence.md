# Persistence

`platform`'s own tables, in the `platform` schema, migrated before every module's.

```mermaid
erDiagram
  COMMAND ||--o{ COMMAND_CHANGE : made
  COMMAND {
    uuid id PK "the Idempotency-Key, or one the dispatcher made"
    uuid account_id
    text name "the use case's permission name"
    text actor_kind "anonymous, person, admin or system"
    uuid person_id "when a person acted"
    timestamptz occurred_at
    timestamptz received_at
    uuid caused_by "the command whose event started it, or none"
    bytea request_hash "none when not claimed"
    uuid run "the run that holds it, none when not claimed"
    text state "running, written or done"
    timestamptz claimed_at "the database's time"
    jsonb result "the answer: a result or a refusal"
  }
  COMMAND_CHANGE {
    uuid id PK
    uuid account_id
    uuid command_id FK
    text table_name
    uuid row_id
    jsonb before
    jsonb after
  }
  EVENT_PUBLICATION {
    uuid id PK
    text listener_id
    text event_type
    text serialized_event
    timestamptz publication_date
    timestamptz completion_date
    text status "PUBLISHED, PROCESSING, COMPLETED, FAILED or RESUBMITTED"
    int completion_attempts "attempts started, 1 when published"
    timestamptz last_resubmission_date
  }
  SHEDLOCK {
    text name PK
    timestamptz lock_until
    timestamptz locked_at
    text locked_by
  }
```

| Table | Notes |
|---|---|
| `command`, `command_change` | Customer tables: the standard policy, by `account_id`. `command` is the log: a row per command, claimed or written, deleted whole after 90 days by Delete old commands (see `command/command-log.md`) |
| `event_publication` | Spring Modulith 2's registry, in its own shape: a row per event and listener (see `event/events.md`). No `account_id`; on the list of tables that belong to no account. An event's account is in its header, inside `serialized_event`. Beside Modulith's indexes, one on the listener and the header's `eventId`, by which `Listening` finds a delivery's attempt |
| `shedlock` | ShedLock's locks for jobs. No `account_id`; on the same list |

- The history trigger's function, and the helpers the policies use, are created by `platform`'s
  migrations, which is why `platform` migrates first.

## The history trigger

- `platform.record_change()` runs `after insert or update or delete`, for each row, on every customer
  table but `command` and `command_change`; `afterMigrate.sql` attaches it to every table with
  `account_id`, and `account`'s migration to `account.account` (see `patterns/tenancy.md`).
- It goes by `session_user`, the role that logged in, not `current_user`: Postgres runs a foreign
  key's cascade as the table's owner, and a cascade is part of the statement that caused it.
- A write in a session that didn't log in as `lume_app`, such as a migration as `lume_owner`,
  passes unlogged.
- A write in a `lume_app` session with no `app.command_id` set fails, a cascade's included: a
  customer table is written only inside a command.
- Otherwise it inserts one `command_change` row per row touched, an update that changed nothing
  included:

  | Column | Holds |
  |---|---|
  | `id` | `uuidv7()` |
  | `account_id` | The row's own; for a table without the column, `current_account()` |
  | `command_id` | `app.command_id` |
  | `table_name` | Schema and table, as `identity.person` |
  | `row_id` | The row's `id`; a table without one fails |
  | `before` | The row before, as JSON; none on an insert |
  | `after` | The row after, as JSON; none on a delete |

- `command_change` points at its command by `(account_id, command_id)`, `on delete cascade`, so
  deleting a command takes its change rows with it. `command` is unique on `(account_id, id)` for
  it, and `command_change` is indexed on `(account_id, command_id)`.
- `lume_app` may read and add change rows, never change or delete them: `afterMigrate.sql` revokes
  `UPDATE` and `DELETE` on `command_change`. Deleting a command still takes its change rows, since
  the cascade runs as the owner.
- A change row holds the whole row, every column. A secret, such as a token's hash, is kept on a
  table without `account_id`, which the trigger never sees.

## Migrations

```mermaid
classDiagram
  class Schema {
    <<data class>>
    +String name
    +String location
    +platform$ Schema
    +of(module)$ Schema
    +ofModules()$ List~Schema~
  }
  class Migrations {
    +migrate(schema)
  }
  class MigrationsDetector
  Migrations ..> Schema
  MigrationsDetector ..> Migrations : tells Spring Boot it initializes the database
```

- `Migrations` runs as the app starts, before anything that uses the database: `MigrationsDetector`
  registers it with Spring Boot as a database initializer, so jOOQ and JDBC wait for it. It
  migrates `Schema.platform` first, then `Schema.ofModules()`.
- Each schema is one Flyway run as `lume_owner` (`spring.flyway.user`), at the database address the
  app uses, with its history in its own `flyway_schema_history`. Each run reads two locations: the
  schema's migrations and the shared callback.
- `platform`'s migrations are in `platform/persistence/migration/`, and the shared
  `afterMigrate.sql` in `platform/persistence/callback/` (see `patterns/tenancy.md`). A module's are
  in its `internal/adapter/persistence/migration/`; `Schema.ofModules()` lists only the `Module`
  entries where that directory exists. A module's schema is its entry's name in lower case.
- Venue and device columns join `command` with the releases that bring venues and devices.

## The jOOQ classes

Every statement against lume's tables goes through the classes jOOQ generates from them. Plain SQL is
left only where no table of ours is involved: transaction settings (`set_config`,
`current_setting`), advisory locks, and the catalog queries of the tenancy tests.

| Schema | Classes in |
|---|---|
| `platform` | `platform.persistence.jooq` |
| A module's | `<module>.internal.adapter.persistence.jooq` |
| `test_module`, in the test sources | `platform.testing.fixtures.module.jooq` |

- The classes are committed, so compiling needs no database, and a schema change shows in its pull
  request. `JooqClassesTest` migrates every schema with `Migrations`, in the same order as the app,
  generates its classes with jOOQ's `KotlinGenerator` against the test Postgres, and fails if they
  differ from the committed ones, a file added or missing included. `./gradlew test -PwriteJooq`
  writes them over the committed ones.
- Tables, keys, indexes and records only: no routines, sequences, POJOs or DAOs, and not
  `flyway_schema_history`. `timestamptz` is `Instant`; a record's `NOT NULL` column is non-null.
- The generated files aren't formatted or linted: ktlint and detekt leave out `**/jooq/**`.
- Only `platform` uses `platform`'s classes, as only a module uses its own; Konsist checks both.
- **A unique constraint that is a rule.** Where a constraint enforces something a person can
  break, such as an address another account already has, the repository catches Spring's
  `DuplicateKeyException` for that constraint, by its name, and throws the module's refusal with the
  exception as its cause. It's an answer, not a failure hidden: any other violation is rethrown as a
  bug. The constraint's name is a constant beside the repository, and a test triggers it.
- **`DuplicateKeyException.violates(constraint)`**, in `platform.persistence`, tells the constraint:
  it reads the name Postgres gives it from the driver's `PSQLException`, never the message's text.
  The driver is a compile dependency for it, and only `platform` imports it (Konsist).
