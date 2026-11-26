# Persistence

`platform`'s own tables, in the `platform` schema, migrated before every module's.

```mermaid
erDiagram
  COMMAND ||--o{ COMMAND_CHANGE : made
  COMMAND {
    uuid id PK "the Idempotency-Key, or one the dispatcher made"
    uuid account_id
    text name "the use case's permission name"
    text actor_kind
    uuid person_id "when a person acted"
    timestamptz occurred_at
    timestamptz received_at
    uuid caused_by "the command whose event started it, or none"
    bytea request_hash "none when not claimed"
    text state "running, written or done"
    timestamptz claimed_at
    jsonb result "cleared after 24 hours"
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
| `command`, `command_change` | Customer tables: the standard policy, by `account_id` |
| `event_publication` | Spring Modulith's registry, in its own shape. No `account_id`; on the list of tables that belong to no account. An event's account is in its header, inside `serialized_event` |
| `shedlock` | ShedLock's locks for jobs. No `account_id`; on the same list |

- The history trigger's function, and the helpers the policies use, are created by `platform`'s
  migrations, which is why `platform` migrates first.
- Venue and device columns join `command` with the releases that bring venues and devices.
