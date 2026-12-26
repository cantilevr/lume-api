# Get an authorization

## What it does

Console's connect page reads the pending authorization, to show the person who is asking before they
allow it: the client's name; for a client with a metadata document, that document's host, and for one
that registered itself, that it's unverified; the host of the authorization's own redirect URI, where
the code would go, shown for every client; and when the request expires. The page lists the person's accounts from List my accounts, offering those
whose permissions hold `identity:agents:connect`.

## Who

`identity:authorizations:view`, held by every `PersonActor`.

## The endpoint

`GET /identity/authorizations/{id}`. It answers 200 with `id`, `clientName`, `clientId`,
`clientKind` (`metadata-document` or `registered`), `redirectHost` and `expiresAt`.

## The query

```mermaid
classDiagram
  class GetAuthorization {
    <<QueryUseCase>>
    +permission AUTHORIZATIONS_VIEW
    +execute(Query) AuthorizationView
  }
  class GetAuthorization_Query {
    +AuthorizationId authorization
  }
  GetAuthorization ..> GetAuthorization_Query
  GetAuthorization ..> AuthorizationView
  GetAuthorization --> AuthorizationReader
```

## Refusals

| Status | Code | When |
|---|---|---|
| 400 | `request.field.malformed`, field `id` | An `id` that isn't a UUID |
| 404 | `identity.authorization.not_found` | No such authorization |
| 422 | `identity.authorization.expired` | Its 10 minutes are up |
| 422 | `identity.authorization.answered` | It was allowed or cancelled already |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as GetAuthorization
  participant Rd as AuthorizationReader
  participant Repo as AuthorizationRepository
  C->>Ctl: GET /identity/authorizations/{id}, with the cookie
  Ctl->>D: ask(GetAuthorization.Query)
  D->>D: allows PersonActor identity:authorizations:view
  D->>UC: execute(query)
  UC->>Rd: get(id)
  Rd->>Repo: find(id), outside any account
  alt none
    Rd-->>Ctl: NotFound, identity.authorization.not_found
  end
  Rd->>Rd: authorization.checkPending(now), refusing one expired or answered
  Rd-->>UC: AuthorizationView, clientKind from its clientId
  UC-->>D: AuthorizationView
  D-->>Ctl: the view
  Ctl-->>C: 200
```
