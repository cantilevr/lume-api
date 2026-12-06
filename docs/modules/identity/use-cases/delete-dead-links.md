# Delete dead links

## What it does

Deletes links that are dead for over a day: used, cancelled or expired, or requested and never issued
for over a day. Answers how many it deleted, which the job's line shows as `count`.

## Who

`identity:links:delete-dead`, held only by the `SystemActor`. Sent once a day by `DeadLinkSweep`.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DeleteDeadLinks {
    <<CommandUseCase>>
    +permission LINKS_DELETE_DEAD
    +execute(Command) Int
  }
  class DeleteDeadLinks_Command
  DeleteDeadLinks ..> DeleteDeadLinks_Command
  DeleteDeadLinks --> LinkStore
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as DeadLinkSweep
  participant D as Dispatcher
  participant UC as DeleteDeadLinks
  participant St as LinkStore
  participant Repo as MagicLinkRepository
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>D: send(DeleteDeadLinks.Command)
  D->>UC: execute(command), not claimed
  UC->>St: deleteDead()
  St->>Repo: deleteDead(now), a bulk delete, checked against the domain (see persistence)
```
