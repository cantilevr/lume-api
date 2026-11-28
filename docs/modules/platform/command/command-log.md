# The command log and transactions

```mermaid
classDiagram
  class CommandLog {
    <<interface>>
    +claim(id, name, actor, account, occurredAt, hash) Claim
    +logUnclaimed(id, name, actor, account, occurredAt)
    +markWritten(id)
    +finish(id, result)
    +release(id)
  }
  class Claim {
    <<sealed>>
    New
    Running
    Written
    Done(result)
  }
  class JooqCommandLog
  JooqCommandLog ..|> CommandLog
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
  LumeTransactionManager ..> CommandLog
```

- A `@Transactional` service method takes its account as a parameter marked `@InAccount`.
  `InAccountAspect` runs just before the transaction opens and hands that account to the transaction
  manager. A test fails on a `@Transactional` method without exactly one `@InAccount` parameter,
  unless it's marked `@OutsideAccount`.
- The account handed over serves the one transaction that method opens. A transaction opened
  further in, such as a `REQUIRES_NEW` method's or one started in code, takes its account from its
  own method; without one, it reads no account, and fails as `tenancy.md` says.
- A method that would join a transaction already open in a different account fails before it runs,
  so a call can never act on one account while its signature names another.
- The `@InAccount` parameter must be an `AccountId`; any other type fails on the method's first call.
- `claim` takes over a claim left running for over a minute in one statement (`update ... where state
  = 'running' and claimed_at < now() - interval '1 minute'`). If it changes a row, this retry runs the
  command; if not, the retry gets the normal answer. Two racing retries can't both win.
- As each transaction opens, `LumeTransactionManager` sets `app.account_id` and `app.command_id`, and
  marks the claim written or logs an unclaimed command under that account.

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
- Each use of a lock is an entry in `LockSpace`, with its own number, the next one up. A number is
  never reused or changed; a removed entry stays, marked retired. A test fails if two entries share a
  number.
- Two keys can rarely hash alike; then two unrelated holders wait for each other for a moment, which
  is harmless.
