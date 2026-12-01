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
| `event_publication` | Spring Modulith's registry, in its own shape. No `account_id`; on the list of tables that belong to no account. An event's account is in its header, inside `serialized_event` |
| `shedlock` | ShedLock's locks for jobs. No `account_id`; on the same list |

- The history trigger's function, and the helpers the policies use, are created by `platform`'s
  migrations, which is why `platform` migrates first.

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
