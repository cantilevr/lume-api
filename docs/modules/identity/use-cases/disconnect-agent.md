# Disconnect an agent

## What it does

An owner disconnects an agent in Settings, theirs or another owner's. The connection ends
(`DISCONNECTED`) and its tokens are deleted, so the agent's next call is refused and its next refresh
fails: it would have to be connected again. Disconnecting an agent that has already ended changes
nothing.

## Who

`identity:agents:disconnect`, a role permission, which `OWNER` grants. Not open to agents.

## The endpoint

`DELETE /accounts/{accountId}/identity/agents/{connectionId}`, with `Idempotency-Key`. It answers
204. It states a fact, so it carries no version.

## The command

`DisconnectAgent.Command : Command<Unit>, ForAccount`, claimed and logged under the account.

```mermaid
classDiagram
  class DisconnectAgent {
    <<CommandUseCase>>
    +permission AGENTS_DISCONNECT
    +execute(Command)
  }
  class DisconnectAgent_Command {
    +AccountId account
    +ConnectionId connection
  }
  DisconnectAgent ..> DisconnectAgent_Command
  DisconnectAgent --> ConnectionStore
```

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.field.malformed`, field `connectionId` | A `connectionId` that isn't a UUID |
| 404 | `identity.agent.not_found` | No such connection in the account |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as DisconnectAgent
  participant St as ConnectionStore
  participant Repo as Repositories
  C->>Ctl: DELETE /accounts/{accountId}/identity/agents/{connectionId}, Idempotency-Key
  Ctl->>D: send(DisconnectAgent.Command)
  D->>D: identity:agents:disconnect in the account, the account open, claim the id
  D->>UC: execute(command)
  UC->>St: end(account, connection, DISCONNECTED)
  St->>Repo: lock(account, connection)
  alt none
    St-->>UC: false
    UC-->>Ctl: NotFound, identity.agent.not_found
  end
  St->>St: connection.end(DISCONNECTED, now), unless it has ended
  St->>Repo: update(connection), deleteOf(the connection), in the account
  St-->>UC: true
  UC-->>D: done
  D-->>Ctl: done
  Ctl-->>C: 204
```

- An agent's call already past the filter when the connection ends finishes; the next one is refused.
