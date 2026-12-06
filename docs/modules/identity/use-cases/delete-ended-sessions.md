# Delete ended sessions

## What it does

Deletes sessions that ended, or went 30 days unused, more than 30 days ago. Answers how many it
deleted, which the job's line shows as `count`.

## Who

`identity:sessions:delete-ended`, held only by the `SystemActor`. Sent once a day by
`EndedSessionSweep`.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DeleteEndedSessions {
    <<CommandUseCase>>
    +permission SESSIONS_DELETE_ENDED
    +execute(Command) Int
  }
  class DeleteEndedSessions_Command
  DeleteEndedSessions ..> DeleteEndedSessions_Command
  DeleteEndedSessions --> SessionStore
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as EndedSessionSweep
  participant D as Dispatcher
  participant UC as DeleteEndedSessions
  participant St as SessionStore
  participant Repo as SessionRepository
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>D: send(DeleteEndedSessions.Command)
  D->>UC: execute(command), not claimed
  UC->>St: deleteEnded()
  St->>Repo: deleteEnded(now), a bulk delete, checked against the domain (see persistence)
```
