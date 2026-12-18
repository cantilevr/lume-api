# List the connected agents

## What it does

An owner lists the agents connected to the account, as Settings shows them: each one's client name,
the host of the redirect URI it was connected with, the person who connected it, when, and when it was last used, newest
first. Only active connections are listed: not ended, and whose latest refresh token hasn't
expired, so an agent unused for 30 days, or one whose code was never exchanged, isn't there.

## Who

`identity:agents:list`, a role permission, which `OWNER` grants. Not open to agents.

## The endpoint

`GET /accounts/{accountId}/identity/agents`. It answers 200 with a list of `AgentResponse`: `id`,
`clientName`, `redirectHost`, `personId`, `personName`, `connectedAt` and `lastUsedAt`. An account has
few agents, so the list isn't paged.

## The query

`ListAgents.Query : Query<List<ConnectionView>>, ForAccount`.

```mermaid
classDiagram
  class ListAgents {
    <<QueryUseCase>>
    +permission AGENTS_LIST
    +execute(Query) List~ConnectionView~
  }
  class ListAgents_Query {
    +AccountId account
  }
  ListAgents ..> ListAgents_Query
  ListAgents ..> ConnectionView
  ListAgents --> ConnectionReader
```

## Refusals

None of its own.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as ListAgents
  participant Rd as ConnectionReader
  participant Repo as AgentConnectionRepository
  C->>Ctl: GET /accounts/{accountId}/identity/agents, with the cookie
  Ctl->>D: ask(ListAgents.Query)
  D->>D: identity:agents:list in the account, the account open
  D->>UC: execute(query)
  UC->>Rd: list(account)
  Rd->>Repo: listActive(account, now), in the account
  Rd-->>UC: ConnectionView each, newest first
  UC-->>D: the list
  D-->>Ctl: the list
  Ctl-->>C: 200
```
