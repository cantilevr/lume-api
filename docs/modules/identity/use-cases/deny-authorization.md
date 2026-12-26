# Deny an authorization

## What it does

The person cancels on Console's connect page. The pending authorization is marked denied, and the
answer is the address Console sends the browser to: the agent's redirect URI with
`error=access_denied`, its `state` and lume's issuer.

## Who

`identity:authorizations:deny`, held by every `PersonActor`: cancelling needs no account.

## The endpoint

`POST /identity/authorizations/{id}/denial`. It answers 200 with `redirectTo`.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DenyAuthorization {
    <<CommandUseCase>>
    +permission AUTHORIZATIONS_DENY
    +execute(Command) String
  }
  class DenyAuthorization_Command {
    +AuthorizationId authorization
  }
  DenyAuthorization ..> DenyAuthorization_Command
  DenyAuthorization --> AuthorizationStore
  DenyAuthorization --> OAuthIssuer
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
  participant UC as DenyAuthorization
  participant St as AuthorizationStore
  participant Repo as AuthorizationRepository
  C->>Ctl: POST /identity/authorizations/{id}/denial, with the cookie
  Ctl->>D: send(DenyAuthorization.Command)
  D->>D: allows PersonActor identity:authorizations:deny
  D->>UC: execute(command), not claimed
  UC->>St: deny(authorization)
  St->>Repo: lock(authorization), outside any account
  alt none
    St-->>Ctl: NotFound, identity.authorization.not_found
  end
  St->>St: authorization.deny(now), refusing one expired or answered
  St->>Repo: update(authorization)
  St-->>UC: the authorization
  UC->>UC: redirectTo, the redirect URI with error access_denied, state and iss added to its query
  UC-->>Ctl: redirectTo
  Ctl-->>C: 200, redirectTo
```

- When the authorization has expired or was answered, Console says so and offers no way back to the
  agent: the agent's own wait has ended by then, and the person starts again from the agent.
