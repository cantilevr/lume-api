# Commands

How a use case runs: the dispatcher, services and transactions, the command log, idempotency, versions
and undo.

## A command, start to end

```mermaid
sequenceDiagram
  autonumber
  participant App
  participant Ctl as Controller
  participant D as Dispatcher
  participant UC as Use case
  participant S as Service
  participant DB as Postgres
  App->>Ctl: a request that changes something, with its Idempotency-Key
  Ctl->>D: send(command)
  D->>D: check the permission, the product, and that the account is open
  D->>DB: claim the command id, marked running, in its own transaction
  alt the id was already claimed
    D-->>App: the stored result, or a 409
  end
  D->>UC: execute(command)
  UC->>UC: calls to outside services, if any, with no transaction
  UC->>S: the one writing call
  S->>DB: begin, set app.account_id and app.command_id, mark the command written
  S->>DB: load, then save where the version matches
  DB->>DB: the trigger copies each changed row into command_change
  S->>DB: publish events into the registry
  S->>DB: commit
  S-->>UC: result
  UC-->>D: result
  D->>DB: store the result, marked done
  D-->>App: the result
```

## The dispatcher

- Every use case is reached through the `Dispatcher`, from controllers, listeners and undo alike.
  Nothing else calls a use case.
- `send(command)` runs a command, `ask(query)` runs a query, and `undo(commandId)` undoes a logged
  command.
- It finds the use case by the command's or query's type, from a map built at startup from every
  `UseCase`. A command declares its result's type, so results stay typed.
- A command or query about an account implements `ForAccount`, carrying its `account`; that's how
  the dispatcher knows which account to check, claim and log under.
- Before the use case runs, it checks the permission (`permissions.md`), the product
  (`tenancy.md`), and that the account is open (`retention.md`). A command sent by a listener is checked
  as the `SystemActor`: the original action was allowed when it was asked for, and what follows is lume
  carrying it out, within what the system may do. Its log entry and its events still name the actor
  who caused the event. For a command that names its
  account, it also claims the id (see Idempotency). A query is never claimed or logged.

## Services and transactions

- A use case calls services only: concrete classes in `application/service/`. A `@Transactional`
  service loads, lets the domain decide, saves and publishes events, through ports. Other services
  wrap an outside service.
- A use case holds no transaction, so its calls to outside services happen outside any.
- A command has one writing transaction: its use case calls at most one service method that writes.
- Events are published by the service, inside its transaction, so they're stored with the change. A
  call that must happen because the change happened, such as an email, goes through an event, after
  the commit.
- A query's service reads in a read-only transaction.
- As each transaction opens, it sets `app.account_id` to the account the service was given. For a
  command's writing transaction, it also sets `app.command_id` and marks the command's row written,
  in the same transaction. A command that wasn't claimed gets its row there, under that account. A
  second writing transaction in one command fails.

## The command log

| Table | Holds |
|---|---|
| `command` | The id, which is the `Idempotency-Key`; the name; the actor (kind, person, device, an agent's connection); the account and venue; when it happened (see `offline.md`) and when it was received; the command whose event caused it, if any; a hash of the request; its state; its result |
| `command_change` | The command's id, the table, the row's id, and the row before and after, as JSON |

- A command that names its account is claimed: its row is written before its use case runs, so the
  log holds it whether or not it writes, whatever started it.
- A command that doesn't name its account isn't claimed, and its `Idempotency-Key` is ignored: it runs
  under a fresh id, so a retry runs it again. It's only made this way when running twice is harmless.
  A listener's such command runs under the id made from its event instead, so a redelivery that
  reaches a writing transaction again is refused as `command.already_done` (see `events.md`).
  The invite is one: it finds or creates its account, and is logged under it when its writing
  transaction opens; a retry sends a fresh link.
- A command that never writes to an account, such as signing in, leaves no log entry; the identity
  tables keep when it happened.
- A command is logged under its use case's permission name, such as `identity:invites:issue`. Once
  commands are logged under a name, the name is permanent.
- `command_change` is written by the history trigger, on every customer table but `command` and
  `command_change` themselves, attached by `platform`'s `afterMigrate.sql`, and to
  `account.account` by its own migration (see `tenancy.md`).
  Every customer table has a single `id` primary key, a UUIDv7, so a change always names its row.
- A write outside a command fails: the trigger refuses when `app.command_id` isn't set. Migrations run
  as `lume_owner` and aren't logged: the trigger records and checks only writes in a session that
  logged in as `lume_app`. That includes the rows a foreign key's cascade changes, which Postgres
  runs as the table's owner. `lume_app` can add change rows, never change or delete them.
- A command's row is kept 90 days, then deleted whole, with its result and its change rows, or sooner
  with its account (see `retention.md`). Deleting a row for retention also deletes its change rows.

## Idempotency

- Every request that changes something carries an `Idempotency-Key`: a UUIDv7 the client makes when
  the person acts, and reuses on every retry. The generated client does this itself (see `openapi.md`).
  A command that names its account and comes without one is refused with a 400,
  `request.idempotency_key.missing`.
- A command started by a listener takes its id from the event and the listener, so an event delivered
  twice runs its command once. A listener reads `command.already_done`, a stored refusal and
  `command.id_reused` as delivered: its command for that event was already handled (see
  `events.md`).
- A job's command has no key: when the actor is the `SystemActor` and no id is bound, the dispatcher
  makes a UUIDv7 for it. Any other actor without one is refused as above.
- An agent's tool call has no key either, and never asks for one: an agent can't be relied on to send
  the same key again when it retries, since a model retrying makes a new call with whatever it
  chooses. The MCP layer binds a fresh UUIDv7 to every call (see `modules/platform/mcp/mcp.md`), so
  a tool call is never replayed. A tool is safe to repeat by what it does instead: a change carries
  the version it read, so a repeat after the first landed is refused `conflict.stale`; publishing what
  is published, or removing what is gone, changes nothing more; and an add refuses a duplicate of what
  the account already has, naming it, so a repeated add is told it's done (see `agents.md`).
- The request's hash is taken over the command as parsed, written out in a fixed form. The same key
  with a different request, or in another account, is refused with a 422, `command.id_reused`.
```mermaid
stateDiagram-v2
  [*] --> Running: the dispatcher claims the id
  Running --> Written: the writing transaction commits
  Written --> Done: the dispatcher stores the result
  Running --> Done: the use case refuses, and the refusal is stored
  Running --> Running: a minute passes with nothing written, and a retry runs it again
  Done --> [*]: 90 days pass
  note right of Running: a retry gets 409 command.in_progress
  note right of Written: a retry gets 409 command.already_done
  note right of Done: a retry gets the stored answer
```

- Before the use case runs, the dispatcher claims the id, committed on its own. A retry gets an
  answer from the row:

  | The row is | The retry gets |
  |---|---|
  | Done | The stored answer: the result, or the refusal |
  | Running | A 409, `command.in_progress` |
  | Written, with no result: the API stopped in between | A 409, `command.already_done`; the app reloads |
  | Done, with a result that no longer reads as the use case's result type | A 409, `command.already_done` |
  | Running for over a minute | A new run, which takes the row over |
  | In another account, or with another request | A 422, `command.id_reused` |

- A refusal is an answer: it's stored, and a retry gets the same refusal. A use case that fails any
  other way, or refuses with a 429 (`TryLater`), leaves the row running, and a retry takes it
  over after a minute. Nothing is written on the failure path.
- A row lives 90 days, longer than any offline command waits (see `offline.md`). A retry after
  that runs the command again.

## Versions

- Every entity has a `version`, starting at 1. The API raises it by one on every change, in the same
  statement that checks it.
- A command that replaces what the person saw carries the `version` it was based on, as a field of
  its command object. A command that states a fact, such as turning a product on, doesn't.
- A version that moved on is refused with a 409, `conflict.stale`.
- A command that states a fact, and reads a row before writing it, locks that row
  (`select ... for update`), so two at once wait for each other and the last one wins: there is
  nothing stale for the person to resolve, so a 409 would be a false refusal.
- Every update still checks the version, whatever the command. One that loses it after a lock is a
  bug, and fails loudly.

## Undo

- An undoable use case implements `Undoable`, whose `undo(commandId)` returns the command that undoes
  it.
- An undo is a use case of its own: its own permission, its own log entry, its own events. It reads
  the original command's change rows, and refuses in its domain's words, such as
  `identity.invite.already_used`.
- `POST /accounts/{accountId}/commands/{commandId}/undo` calls `Dispatcher.undo`, which:
  1. finds the command in the log, in that account, or answers 404;
  2. refuses with a 422, `command.not_undoable`, unless the command changed something: it's
     `written`, or `done` with a result rather than a refusal;
  3. finds the use case that ran it; if that use case isn't `Undoable`, it refuses with a 422,
     `command.not_undoable`;
  4. sends the command that `undo` returned.
- A command can be undone while its row is kept: 90 days.
- Other modules follow an undo through its ordinary events. Rows are never put back generically.

```mermaid
sequenceDiagram
  autonumber
  participant App
  participant D as Dispatcher
  participant Log as Command log
  participant O as The original use case
  participant U as The undo use case
  App->>D: POST the undo of a command
  D->>Log: find the command, in this account
  alt not found
    D-->>App: 404
  end
  D->>D: find the use case that ran it, by its name
  alt it is not Undoable
    D-->>App: 422 command.not_undoable
  end
  D->>O: undo(commandId)
  O-->>D: the undo's command
  D->>U: send it, as any command: checks, claim, log
  U->>Log: read the original's change rows
  U-->>D: the result, or a refusal in its domain's words
  D-->>App: the result
```
