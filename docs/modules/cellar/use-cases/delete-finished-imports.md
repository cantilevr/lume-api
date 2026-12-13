# Delete finished imports

## What it does

Deletes an account's imports that finished 30 days ago or more (see `patterns/retention.md`). Their
change rows stay with the command log, and their files went at the first sweep after they finished.
It also fails, as `UNREADABLE`, an import still running an hour after it started, so none stays
running for ever, such as one whose run was skipped because Cellar was turned off before it ran.

## Who

`cellar:imports:delete`, held only by the `SystemActor`. Sent by `FinishedImportCleanup`, a daily job,
once per open account, Cellar on or off: a job's command isn't checked for the product (see
`patterns/tenancy.md`).

## The command

`DeleteFinishedImports.Command : Command<Int>, ForAccount`, answering how many it deleted. It calls
`ImportStore.cleanUp(account)`, its one writing transaction, which deletes through
`ImportRepository.deleteFinishedBefore` with the account and the clock's now less 30 days, then fails, as
`UNREADABLE`, the imports `runningSince` finds started over an hour ago and still running, publishing
`ImportFinished` for each.

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as FinishedImportCleanup
  participant Dir as AccountDirectory
  participant D as Dispatcher
  participant UC as DeleteFinishedImports
  participant St as ImportStore
  participant Repo as ImportRepository
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>Dir: openAccounts(), Cellar on or off
  loop each account
    J->>D: send(DeleteFinishedImports.Command)
    D->>UC: execute(command), claimed under the account
    UC->>St: cleanUp(account), one transaction
    St->>Repo: deleteFinishedBefore(account, now less 30 days)
    St->>Repo: runningSince(account, now less 1 hour), then fail each as UNREADABLE, with ImportFinished
  end
```
