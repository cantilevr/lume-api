# The command log and transactions

```mermaid
classDiagram
  class CommandLog {
    <<interface>>
    +claim(account, id, hash) Claim
    +log(connection, entry)
    +finish(id, run, result)
    +release(id, run)
    +clearResults()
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
    <<data class>>
    +CommandId id
    +AccountId account
    +String name
    +String actorKind
    +PersonId? person
    +Instant occurredAt
    +Instant receivedAt
    +RunId? run
  }
  class RunId {
    <<value class>>
    +UUID value
  }
  class JooqCommandLog
  JooqCommandLog ..|> CommandLog
  class RunningCommand {
    +CommandId id
    +String name
    +RunId? run
    +around(work)
    +current()$ RunningCommand?
  }
  class CommandJson {
    +hash(name, command) ByteArray
    +write(result) String
    +read(result, type) Any?
  }
  class ClearResults {
    +clear()
  }
  class InAccount {
    <<annotation>>
  }
  class OutsideAccount {
    <<annotation>>
  }
  class InAccountAspect
  class LumeTransactionManager {
    +prepareTransactionalConnection(connection, definition)
  }
  InAccountAspect ..> InAccount : reads the annotated argument
  InAccountAspect ..> OutsideAccount : opens the transaction outside any account
  InAccountAspect ..> LumeTransactionManager : hands it the account
  LumeTransactionManager ..> CurrentCall
  LumeTransactionManager ..> RunningCommand
  LumeTransactionManager ..> CommandLog : log
  ClearResults ..> CommandLog : clearResults
```

- A `@Transactional` service method takes its account as a parameter marked `@InAccount`.
  `InAccountAspect` runs just before the transaction opens and hands that account to the transaction
  manager. A test fails on a `@Transactional` method without exactly one `@InAccount` parameter,
  unless it's marked `@OutsideAccount`, and on a class marked `@Transactional` as a whole, which the
  aspect can't see.
- The account handed over serves the one transaction that method opens. A transaction opened
  further in, such as a `REQUIRES_NEW` method's or one started in code, takes its account from its
  own method; without one, it reads no account, and fails as `tenancy.md` says.
- A method that would join a transaction already open in a different account fails before it runs,
  so a call can never act on one account while its signature names another.
- The `@InAccount` parameter must be an `AccountId`; any other type fails on the method's first call.

## Claims

- `claim` runs in its own transaction, in the command's account, and inserts a running claim into
  `platform.command_claim` unless the id is already in that account's log. It answers:
  - `New(run)` when it inserted one, or took over a stale one, with the run that now holds it;
  - `Reused` when the claim is another account's or holds another hash;
  - `Written` when the claim is written, or when there is no claim but the log holds the id (its claim
    was cleared, so a late retry never runs a logged command again);
  - `Done(result)` with the stored result;
  - `Running` otherwise.

  If the insert found a claim that is gone by the time it's read (its run released it, or it was
  cleared) and the id isn't in the log, `claim` tries again, up to three times, and then answers
  `Running`.
- It takes over a claim left running for over a minute in one statement (`update ... where state =
  'running' and claimed_at < now() - interval '1 minute'`), giving it a new run. If it changes a row,
  this retry runs the command; if not, the retry gets `Running`. Two racing retries can't both win.
- Each claim names the run that holds it, a random `RunId`. `finish`, `release` and marking the claim
  written match on it, so a run whose claim was taken over can't finish, release or mark the new
  run's claim: its writing transaction fails instead.
- Claim times come from the database's clock, as ShedLock's do.
- `finish` stores the result, marked done; `release` deletes a claim still running. Both run outside
  any account, since `command_claim` has no policy, and touch the claim only if their run holds it.
- `CommandJson` hashes a command (SHA-256 over its name and its JSON, keys in alphabetical order),
  writes a result as JSON, and reads it back as the use case's result type. A `Unit` result is
  stored as JSON `null`.

## Logging

- The dispatcher binds a `RunningCommand` (its id, its name, and its run if it was claimed) around the
  use case, in a `ScopedValue`.
- As each transaction opens, `LumeTransactionManager` sets `app.account_id`. When the transaction is
  in an account, isn't read-only, and a `RunningCommand` is bound, it also sets `app.command_id` and
  calls `log` on the transaction's own connection, through the app's jOOQ configuration: it writes
  the `command` row, and for a claimed command flips its run's claim to written, in the same
  transaction. A read-only transaction, or one
  outside any account, is neither logged nor marked.
- The row names the actor who caused the command (`causedBy`, else the actor) as `actor_kind`
  (`anonymous`, `person`, `admin` or `system`) and `person_id`; `occurred_at` from `CurrentCall`; and
  `received_at` from the clock. `caused_by` stays empty until events bring the causing command.
- A command has one writing transaction: a second would write its log row again, and fails.
- `JooqCommandLog` is reached by `LumeTransactionManager` through an `ObjectProvider`, since jOOQ's
  own beans need the transaction manager first.

## Clear results

- `ClearResults`, in `platform.command` (`platform` has no `adapter/job/`), runs hourly (`0 0 * * * *`) under the lock
  `clear-results`. It calls `clearResults`, one statement over every account: it deletes claims done
  or written over 24 hours ago, with their results, and claims left running over an hour.
- It sends no command: it is the log's own upkeep, needs no permission, and would otherwise log itself
  in the log it clears.

## Locks

```mermaid
classDiagram
  class LockSpace {
    <<enum>>
    INVITE_EMAIL(1)
    SIGN_IN_EMAIL(2)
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
- `TransactionLocks.lock` fails when no transaction is open, since the lock ends with one.
- Each use of a lock is an entry in `LockSpace`, with its own number, the next one up. A number is
  never reused or changed; a removed entry stays, marked retired. A test fails if two entries share a
  number.
- Two keys can rarely hash alike; then two unrelated holders wait for each other for a moment, which
  is harmless.
