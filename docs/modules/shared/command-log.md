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
  class InAccountAspect
  class LumeTransactionManager {
    +prepareTransactionalConnection(connection, definition)
  }
  InAccountAspect ..> InAccount : reads the annotated argument
  InAccountAspect ..> LumeTransactionManager : hands it the account
  LumeTransactionManager ..> CurrentCall
  LumeTransactionManager ..> CommandLog
```

- A `@Transactional` service method takes its account as a parameter marked `@InAccount`.
  `InAccountAspect` runs just before the transaction opens and hands that account to the transaction
  manager. A test fails on a `@Transactional` method without exactly one `@InAccount` parameter,
  unless it's marked as outside any account.
- As each transaction opens, `LumeTransactionManager` sets `app.account_id` and `app.command_id`, and
  marks the claim written or logs an unclaimed command under that account.
