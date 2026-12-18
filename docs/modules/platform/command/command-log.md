# The command log and transactions

```mermaid
classDiagram
  class CommandLog {
    <<interface>>
    +claim(account, entry, hash) Claim
    +written(account, command)
    +finish(account, id, run, answer)
    +release(account, id, run)
    +deleteOld(account, before) Int
  }
  class Claim {
    <<sealed>>
    New(run)
    Running
    Written
    Done(result)
    Reused
  }
  class LogEntry {
    +CommandId id
    +String name
    +String actorKind
    +PersonId? person
    +ConnectionId? connection
    +Instant occurredAt
    +Instant receivedAt
  }
  class RunningCommand {
    <<scoped value>>
    +LogEntry entry
    +RunId? run
  }
  class RunId {
    <<value class>>
    +UUID value
  }
  class JooqCommandLog
  JooqCommandLog ..|> CommandLog
  class CommandWrites {
    <<aspect>>
    +markWritten()
  }
  class DeleteOldCommands {
    <<job>>
  }
  class InAccount {
    <<annotation>>
  }
  class OutsideAccount {
    <<annotation>>
  }
  class EveryAccount {
    <<annotation>>
  }
  class InAccountAspect
  class LumeTransactionManager {
    +prepareTransactionalConnection(connection, definition)
  }
  InAccountAspect ..> InAccount : reads the annotated argument
  InAccountAspect ..> OutsideAccount : opens the transaction outside any account
  InAccountAspect ..> EveryAccount : opens it across every account
  InAccountAspect ..> LumeTransactionManager : hands it the account
  CommandWrites ..> RunningCommand
  CommandWrites ..> CommandLog : marks written
  DeleteOldCommands ..> CommandLog
  DeleteOldCommands ..> AccountDirectory : account by account
```

- A `@Transactional` service method takes its account as a parameter marked `@InAccount`.
  `InAccountAspect` runs just before the transaction opens and hands that account to the transaction
  manager, which sets `app.account_id` and nothing else. An `@EveryAccount` method's transaction is
  outside any account and also sets `app.admin`, which only `account`, `account_product` and
  `account_language` read, and `cellar.wine` for its published wines only (see
  `patterns/tenancy.md`). A test fails on a `@Transactional` method without exactly one `@InAccount`
  parameter, unless it's marked `@OutsideAccount` or `@EveryAccount`, and on a class that is
  `@Transactional` as a whole. Transactions are only ever opened by `@Transactional`: a test fails
  on `TransactionTemplate` outside `platform`.
- The account handed over serves the one transaction that method opens. A transaction opened
  further in, such as a `REQUIRES_NEW` method's, takes its account from its own method; without one,
  it reads no account, and fails as `tenancy.md` says.
- A method that would join a transaction already open in a different account fails before it runs,
  so a call can never act on one account while its signature names another. So does an `@InAccount`
  method that would join one outside any account. An `@OutsideAccount` method, or one with no
  marker, joins whatever transaction is open but one across every account: its marker applies only to
  a transaction it opens itself. An `@EveryAccount` method joins only a transaction across every
  account, and nothing else joins one, so a call can't read every account without knowing it, or
  pick up `app.admin` from a transaction it joined.
- The `@InAccount` parameter must be an `AccountId`; any other type fails on the method's first call.

## A command's row

A command has one row in `platform.command`, under its account and the standard policy, written in
three steps, each committed on its own:

1. **The claim.** Before the use case runs, `claim` inserts the row, `running`, with the request's
   hash, the database's time as `claimed_at`, and a fresh `RunId`, in its own transaction:
   `insert ... on conflict do nothing`, then, if nothing was inserted, a select of the row by
   its id. Nothing else changes. The row is how every other request with the same id sees that the
   command is taken. The insert names no conflict target: `command` is unique on `id` and on
   `(account_id, id)`, which `command_change` references, and two racing claims in one account can
   meet on either. Any unique constraint added to `command` is read the same way: as the id being
   taken.
2. **The change.** The use case's one writing transaction makes its changes and marks the row
   `written`, in that same transaction, so the two commit together or not at all.
3. **The answer.** The dispatcher stores the result on the row, `done`, with `finish`. A refusal is
   an answer like any other, and is stored the same way, except `TryLater` (a 429), which
   says to try again: it leaves the row running, as a crash does, and `Unavailable` (a 503), which
   releases the claim with `release`, so the client's retry, a moment later, runs the command at
   once. Any other failure leaves the row running too, and writes nothing, so a retry takes it over
   after a minute.

- `claim` answers from the row it finds:

  | It finds | `claim` answers |
  |---|---|
  | No row: it inserts one | `New(run)` |
  | A row in another account: the insert conflicts, and the select finds nothing, since the policy hides the row | `Reused` |
  | A row with another hash | `Reused` |
  | `running`, claimed under a minute ago | `Running` |
  | `running`, claimed over a minute ago | `New(run)`, having taken it over |
  | `written` | `Written` |
  | `done` | `Done(result)` |

- A takeover is one statement, which gives the row a new run: `update ... set run = ?, claimed_at =
  now() where id = ? and state = 'running' and claimed_at < now() - interval '1 minute'`. If it
  changes the row, this retry runs the command; if not, another retry won it, and this one is
  answered `Running`. Two racing retries can't both win.
- A run that was taken over can't write: marking the row `written`, and `finish`, both match on the
  row's `run`, so the old run's transaction fails and rolls back. Its outside work, done before its
  write, may already have happened twice; that needs the run to hang for over a minute, and is
  accepted.
- `command.id` is unique across every account, not within one as `tenancy.md` has it: it's the
  client's key, and a conflict on a hidden row is how another account's use of it is seen. A
  conflict whose row has gone by the select, deleted at 90 days in between, is answered `Reused`
  too; it needs a retry 90 days late, and is accepted.
- `release` deletes the row where it's still `running` under the command's `run`. A row that was
  written, or taken over by another run, is left as it is. `Unavailable` comes from an outside call,
  made before the command's write, so its row is still running, and its write, if any, rolled back.
- `finish` stores the answer where the row has the command's `run`. If the row exists under another
  run, it was taken over, and `finish` fails. If there's no row at all, the account was purged by
  the command itself (see `patterns/retention.md`), and there's nothing to store.

## Marking the row written

- The dispatcher binds `RunningCommand` only around the use case's `execute`, so `claim` and
  `finish` never meet `CommandWrites`.
- `CommandWrites` is an aspect just inside the transaction interceptor. Its order is
  `LOWEST_PRECEDENCE`, and the interceptor's is set one before it with
  `@EnableTransactionManagement(order = ...)`; `InAccountAspect` stays first, outside the
  transaction.
- Before a `@Transactional` method runs, when a `RunningCommand` is bound, the method has just begun
  a new transaction, it isn't read-only, and it's in an account, `CommandWrites` calls `written`,
  through the normal `DSLContext`:
  1. it sets `app.command_id` for the transaction;
  2. for a claimed command, it marks its row `written`, where the row is `running` with the command's
     `run`, and fails if no row matches;
  3. for a command that wasn't claimed, it inserts the row, `written`, with no hash and no run. It
     stays `written`: there's no result to store. If the id is already there from an earlier run, as
     when a listener's command is delivered again after it wrote, it refuses with a 409
     `command.already_done`. `RunningCommand` remembers that it wrote, so a second writing
     transaction in the same run fails loudly instead.
- A method that joins an outer transaction isn't new, so it's skipped. A second writing transaction
  in one command (a `REQUIRES_NEW`, or a second service call) finds the row already `written` and
  fails, which enforces one writing transaction per command. A read in a command must be
  `readOnly = true`, or it counts as the writing transaction and the real write fails; that fails
  every time, so the use case's first test shows it.
- A test checks the order: a use case that refuses after its write leaves the row `running` until
  the dispatcher stores the refusal, so the mark was rolled back with the change.

## Keeping the log

- A row is kept 90 days from its `received_at`, which every row has, then deleted whole, with its
  result. Seven days is the longest a command can
  wait offline before it's sent (see `patterns/offline.md`), so every retry finds its row.
- `DeleteOldCommands`, `platform`'s daily job (`lume.commands.delete-old-cron`, 03:15 UTC unless
  set), goes account by account through
  `AccountDirectory.openAccounts()`, and calls `deleteOld` for each, in its own transaction in that
  account. It's the log's own upkeep, so it sends no command; a command that deleted the log would
  log itself.
- A row left `running` by a crash that was never retried stays until its 90 days are up, harmlessly.
- A command's change rows are kept with it, but those about rows a retention command deletes go
  sooner, with that delete, through `ChangeHistory.erase` (see `persistence/persistence.md`, Erasing
  history).

## Locks

```mermaid
classDiagram
  class LockSpace {
    <<enum>>
    INVITE_EMAIL(1)
    WINE_IDENTITY(2)
    +Int number
  }
  class TransactionLocks {
    <<interface>>
    +lock(space, key)
  }
  class JooqTransactionLocks
  JooqTransactionLocks ..|> TransactionLocks
  TransactionLocks ..> LockSpace
```

- A lock held until the current transaction ends is taken with `TransactionLocks.lock(space, key)`.
  Its jOOQ adapter is the only code that calls Postgres for it:
  `pg_advisory_xact_lock(space.number, hashtext(key))`.
- `WINE_IDENTITY` is `cellar`'s duplicate check, keyed by the account: adding or changing wines takes
  it before looking for the same wine, so two adds of one wine at once wait for each other and the
  second is refused as a duplicate.
- Each use of a lock is an entry in `LockSpace`, with its own number, the next one up. A number is
  never reused or changed; a removed entry stays, marked retired. A test fails if two entries share a
  number.
- Two keys can rarely hash alike; then two unrelated holders wait for each other for a moment, which
  is harmless.
