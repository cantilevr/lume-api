# Delete finished imports

## What it does

Deletes an account's imports that finished 30 days ago or more (see `patterns/retention.md`). Their
change rows stay with the command log, and their files went at the first sweep after they finished.
It also fails, as `UNREADABLE`, an import still running an hour after it started, so none stays
running for ever, such as one whose run was skipped while Cellar was off.

## Who

`cellar:imports:delete`, held only by the `SystemActor`. Sent by `FinishedImportCleanup`, a daily job,
once per open account; skipped quietly for an account with Cellar off.

## The command

`DeleteFinishedImports.Command : Command<Int>, ForAccount`, answering how many it deleted. It calls
`ImportStore.deleteFinished(account)`, which deletes through `ImportRepository.deleteFinishedBefore`
with the clock's now less 30 days, then `ImportStore.failStuck(account)`, which fails the imports
started over an hour ago that are still running.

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
  J->>Dir: openAccountsWith(cellar)
  loop each account
    J->>D: send(DeleteFinishedImports.Command)
    D->>UC: execute(command), claimed under the account
    UC->>St: deleteFinished(account)
    St->>Repo: deleteFinishedBefore(now less 30 days)
    UC->>St: failStuck(account)
    St->>Repo: runningSince(now less 1 hour), then fail each as UNREADABLE, with ImportFinished
  end
```
