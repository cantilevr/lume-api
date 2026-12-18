# Revoke an agent token

## What it does

An agent revokes one of its tokens, as when its user removes lume from it (RFC 7009). Revoking a live
token of either kind ends the whole connection (`REVOKED`), and both its tokens with it: lume never
keeps a connection half alive. A token that's unknown, another client's, expired or rotated changes
nothing, and the answer is the same, 200 (RFC 7009, 2.2).

## Who

`identity:agent-tokens:revoke`, held by the `AnonymousActor`: the token is the credential.

## The endpoint

`POST /oauth/revoke`, form-encoded, with `token`, `client_id` and, optionally, `token_type_hint`,
which is ignored. It answers 200 with no body.

## The command

Not claimed: it names no account. Ending the connection is logged under its account, as its writing
transaction opens.

```mermaid
classDiagram
  class RevokeAgentToken {
    <<CommandUseCase>>
    +permission AGENT_TOKENS_REVOKE
    +execute(Command)
  }
  class RevokeAgentToken_Command {
    +AgentTokenValue? token
    +String clientId
  }
  RevokeAgentToken ..> RevokeAgentToken_Command
  RevokeAgentToken --> AgentTokenReader
  RevokeAgentToken --> ConnectionStore
```

## Refusals

| Status | `error` | Code | When |
|---|---|---|---|
| 400 | `invalid_request` | `identity.agent_request.invalid` | No `token` or `client_id`, or one sent twice |

Anything else answers 200.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant Ctl as OAuthController
  participant D as Dispatcher
  participant UC as RevokeAgentToken
  participant Rd as AgentTokenReader
  participant CS as ConnectionStore
  A->>Ctl: POST /oauth/revoke, token and client_id
  Ctl->>Ctl: AgentTokenValue.parse(token), none when not a token's form
  Ctl->>D: send(RevokeAgentToken.Command)
  D->>D: allows the actor identity:agent-tokens:revoke
  D->>UC: execute(command), not claimed
  UC->>Rd: liveConnectionOf(token, clientId), outside any account
  alt no token, another client's, expired, rotated, or its connection ended
    UC-->>Ctl: done, nothing to do
  end
  UC->>CS: end(account, connection, REVOKED)
  CS->>CS: lock the connection, end it unless it has ended, delete its tokens, in the account
  UC-->>Ctl: done
  Ctl-->>A: 200
```
