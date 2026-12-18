# Get an agent authorization

## What it does

Console's connect page reads the pending authorization, to show the person who is asking before they
allow it: the client's name; for a client with a metadata document, that document's host, and for one
that registered itself, that it's unverified; the host of the authorization's own redirect URI, where
the code would go, shown for every client; and when the request expires. The page lists the person's accounts from List my accounts, offering those
whose permissions hold `identity:agents:connect`.

## Who

`identity:agent-authorizations:view`, held by every `PersonActor`.

## The endpoint

`GET /identity/agent-authorizations/{id}`. It answers 200 with `id`, `clientName`, `clientId`,
`clientKind` (`metadata-document` or `registered`), `redirectHost` and `expiresAt`.

## The query

```mermaid
classDiagram
  class GetAgentAuthorization {
    <<QueryUseCase>>
    +permission AGENT_AUTHORIZATIONS_VIEW
    +execute(Query) AuthorizationView
  }
  class GetAgentAuthorization_Query {
    +AgentAuthorizationId authorization
  }
  GetAgentAuthorization ..> GetAgentAuthorization_Query
  GetAgentAuthorization ..> AuthorizationView
  GetAgentAuthorization --> AuthorizationReader
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `identity.agent_authorization.not_found` | No such authorization, or an id that isn't a UUID |
| 422 | `identity.agent_authorization.expired` | Its 10 minutes are up |
| 422 | `identity.agent_authorization.answered` | It was allowed or cancelled already |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as GetAgentAuthorization
  participant Rd as AuthorizationReader
  C->>Ctl: GET /identity/agent-authorizations/{id}, with the cookie
  Ctl->>D: ask(GetAgentAuthorization.Query)
  D->>D: allows PersonActor identity:agent-authorizations:view
  D->>UC: execute(query)
  UC->>Rd: get(id), outside any account, with its client
  alt none
    UC-->>Ctl: NotFound, identity.agent_authorization.not_found
  end
  UC->>UC: isPending(now), else expired or answered
  UC-->>D: AuthorizationView
  D-->>Ctl: the view
  Ctl-->>C: 200
```
