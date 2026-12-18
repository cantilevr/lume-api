# Delete ended connections

## What it does

Deletes an account's connections that ended 30 days ago (by when they ended), or stopped being active
30 days ago (their latest refresh token expired, or their code was never exchanged and they were
made then), with their tokens and their change rows. Answers how many connections it
deleted, which `AgentSweep` adds to its line's count.

## Who

`identity:agents:delete-ended`, held only by the `SystemActor`. Sent by `AgentSweep`, once per open
account.

## The command

`DeleteEndedConnections.Command : Command<Int>, ForAccount`, claimed under its account with a fresh
command id, and logged.

```mermaid
classDiagram
  class DeleteEndedConnections {
    <<CommandUseCase>>
    +permission AGENTS_DELETE_ENDED
    +execute(Command) Int
  }
  class DeleteEndedConnections_Command {
    +AccountId account
  }
  DeleteEndedConnections ..> DeleteEndedConnections_Command
  DeleteEndedConnections --> ConnectionStore
  ConnectionStore --> ChangeHistory
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as AgentSweep
  participant D as Dispatcher
  participant UC as DeleteEndedConnections
  participant St as ConnectionStore
  participant Repo as Repositories
  J->>J: the open accounts, from AccountDirectory
  loop each open account, in turn
    J->>D: send(DeleteEndedConnections.Command), as the SystemActor
    D->>D: claim a fresh id under the account
    D->>UC: execute(command)
    UC->>St: deleteInactive(account)
    St->>Repo: AgentConnectionRepository.deleteInactive(account, now), in the account
    St->>Repo: AgentTokenRepository.deleteOf(the deleted connections)
    St->>Repo: ChangeHistory.erase(account, identity.agent_connection, their ids), joining the same transaction
    St-->>UC: how many
  end
```

- The deleted connections' change rows go in the same transaction, the old ones and those the
  deletion wrote, as `patterns/retention.md` has every retention delete do: a connection names a
  person. Only the command's own log entry stays.
