# Delete dead OAuth data

## What it does

Deletes what agents leave behind that belongs to no account: authorizations dead a day, access
tokens and rotated refresh tokens expired a day, tokens whose connection no longer exists (its
account purged), and clients last used 90 days ago that no connection, nor any authorization still kept, names. A connection's latest
refresh token isn't touched: it goes with its connection. Answers how many rows it
deleted in all, for the job's line.

## Who

`identity:oauth-data:delete-dead`, held only by the `SystemActor`. Sent once a day by `OAuthSweep`,
before it goes account by account.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DeleteDeadOAuthData {
    <<CommandUseCase>>
    +permission OAUTH_DATA_DELETE_DEAD
    +execute(Command) Int
  }
  class DeleteDeadOAuthData_Command
  DeleteDeadOAuthData ..> DeleteDeadOAuthData_Command
  DeleteDeadOAuthData --> AuthorizationStore
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant J as OAuthSweep
  participant D as Dispatcher
  participant UC as DeleteDeadOAuthData
  participant St as AuthorizationStore
  participant Repo as Repositories
  J->>J: holding its lock, Jobs runs it as the SystemActor
  J->>D: send(DeleteDeadOAuthData.Command)
  D->>UC: execute(command), not claimed
  UC->>St: deleteDead()
  St->>Repo: AuthorizationRepository.deleteDead(now)
  St->>Repo: OAuthTokenRepository.deleteExpired(now)
  St->>Repo: OAuthTokenRepository.deleteOrphaned()
  St->>Repo: OAuthClientRepository.deleteUnused(now)
  St-->>UC: the rows deleted
```

- All four deletes run in one transaction outside any account, each a bulk delete checked against
  the domain (see `persistence.md`).
