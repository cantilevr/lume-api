# Delete dead agent data

## What it does

Deletes what agents leave behind that belongs to no account: authorizations dead a day, access
tokens and rotated refresh tokens expired a day, tokens whose connection no longer exists (its
account purged), and clients last used 90 days ago that no connection names. A connection's latest
refresh token isn't touched: it goes with its connection. Answers how many rows it
deleted in all, for the job's line.

## Who

`identity:agents:delete-dead`, held only by the `SystemActor`. Sent once a day by `AgentSweep`,
before it goes account by account.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DeleteDeadAgentData {
    <<CommandUseCase>>
    +permission AGENTS_DELETE_DEAD
    +execute(Command) Int
  }
  class DeleteDeadAgentData_Command
  DeleteDeadAgentData ..> DeleteDeadAgentData_Command
  DeleteDeadAgentData --> AuthorizationStore
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as AgentSweep
  participant D as Dispatcher
  participant UC as DeleteDeadAgentData
  participant St as AuthorizationStore
  participant Repo as Repositories
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>D: send(DeleteDeadAgentData.Command)
  D->>UC: execute(command), not claimed
  UC->>St: deleteDead()
  St->>Repo: AgentAuthorizationRepository.deleteDead(now)
  St->>Repo: AgentTokenRepository.deleteExpired(now)
  St->>Repo: AgentTokenRepository.deleteOrphaned()
  St->>Repo: AgentClientRepository.deleteUnused(now)
  St-->>UC: the rows deleted
```

- All three deletes run in one transaction outside any account, each a bulk delete checked against
  the domain (see `persistence.md`).
