# Deny an agent authorization

## What it does

The person cancels on Console's connect page. The pending authorization is marked denied, and the
answer is the address Console sends the browser to: the agent's redirect URI with
`error=access_denied`, its `state` and lume's issuer.

## Who

`identity:agent-authorizations:deny`, held by every `PersonActor`: cancelling needs no account.

## The endpoint

`POST /identity/agent-authorizations/{id}/denial`. It answers 200 with `redirectTo`.

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class DenyAgentAuthorization {
    <<CommandUseCase>>
    +permission AGENT_AUTHORIZATIONS_DENY
    +execute(Command) String
  }
  class DenyAgentAuthorization_Command {
    +AgentAuthorizationId authorization
  }
  DenyAgentAuthorization ..> DenyAgentAuthorization_Command
  DenyAgentAuthorization --> AuthorizationStore
  DenyAgentAuthorization --> AgentIssuer
```

## Refusals

| Status | Code | When |
|---|---|---|
| 404 | `identity.agent_authorization.not_found` | No such authorization |
| 422 | `identity.agent_authorization.expired` | Its 10 minutes are up |
| 422 | `identity.agent_authorization.answered` | It was allowed or cancelled already |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant C as Console
  participant Ctl as AgentController
  participant D as Dispatcher
  participant UC as DenyAgentAuthorization
  participant St as AuthorizationStore
  participant Repo as AgentAuthorizationRepository
  C->>Ctl: POST /identity/agent-authorizations/{id}/denial, with the cookie
  Ctl->>D: send(DenyAgentAuthorization.Command)
  D->>D: allows PersonActor identity:agent-authorizations:deny
  D->>UC: execute(command), not claimed
  UC->>St: deny(authorization)
  St->>Repo: lock(authorization), outside any account
  St->>St: authorization.deny(now), refusing one expired or answered
  St->>Repo: update(authorization)
  St-->>UC: the authorization
  UC->>UC: redirectTo, the redirect URI with error access_denied, state and iss added to its query
  UC-->>Ctl: redirectTo
  Ctl-->>C: 200, redirectTo
```

- When the authorization has expired or was answered, Console says so and offers no way back to the
  agent: the agent's own wait has ended by then, and the person starts again from the agent.
