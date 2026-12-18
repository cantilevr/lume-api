# Refresh an agent's tokens

## What it does

The agent trades its refresh token for a new pair, as its access token runs out. Every refresh
rotates: the refresh token sent can't be used again, and the new one lasts 30 days from now, so a
connection lives as long as its agent keeps using it, and stops after 30 days without. A rotated
refresh token sent again means someone else holds it: the connection ends (`REFRESH_REUSED`). A
person who no longer holds `identity:agents:connect` in the account, by leaving it or by a change of
role, has their connection ended at this point too (`MEMBERSHIP_GONE`).

## Who

`identity:agent-tokens:issue`, held by the `AnonymousActor`: the refresh token is the credential,
checked by the use case.

## The endpoint

`POST /oauth/token`, form-encoded, with `grant_type=refresh_token`, `refresh_token`, `client_id` and,
if sent, `resource`, which is optional, as decided, and must be `<issuer>/mcp` when sent. It answers
200 as the exchange does.

## The command

Not claimed: it names no account. A refresh writes no customer row, so it isn't logged; ending a
connection is, under its account, as its writing transaction opens.

```mermaid
classDiagram
  class RefreshAgentTokens {
    <<CommandUseCase>>
    +permission AGENT_TOKENS_ISSUE
    +execute(Command) IssuedTokens
  }
  class RefreshAgentTokens_Command {
    +AgentTokenValue refresh
    +String clientId
    +String? resource
  }
  RefreshAgentTokens ..> RefreshAgentTokens_Command
  RefreshAgentTokens ..> IssuedTokens
  RefreshAgentTokens --> AgentClientReader
  RefreshAgentTokens --> AgentTokenReader
  RefreshAgentTokens --> PersonReader
  RefreshAgentTokens --> AgentTokenStore
  RefreshAgentTokens --> ConnectionStore
  RefreshAgentTokens --> RateLimits
```

## Refusals

| Status | `error` | Code | When |
|---|---|---|---|
| 400 | `invalid_request` | `identity.agent_request.invalid` | A parameter missing, or sent twice |
| 400 | `invalid_target` | `identity.agent_request.resource_invalid` | A `resource` other than `<issuer>/mcp` |
| 401 | `invalid_client` | `identity.agent_client.unknown` | A `client_id` no client has |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | Not a refresh token's form, or no refresh token has it, an access token's secret sent as one included |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | It expired, or belongs to another client |
| 429 | `temporarily_unavailable`, with `Retry-After` | `request.too_many` | Over 60 refreshes in the last hour on its connection |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | Its connection ended |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | Its person no longer holds `identity:agents:connect` there; the connection ends |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | It was rotated under 10 seconds ago; the connection stays |
| 400 | `invalid_grant` | `identity.agent_token.invalid` | It was rotated 10 seconds ago or more; the connection ends |

All the `invalid_grant` ones get the same answer.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant Ctl as OAuthController
  participant D as Dispatcher
  participant UC as RefreshAgentTokens
  participant Rd as AgentTokenReader
  participant P as PersonReader
  participant St as AgentTokenStore
  participant CS as ConnectionStore
  participant RL as RateLimits
  participant Repo as AgentTokenRepository
  A->>Ctl: POST /oauth/token, grant_type refresh_token
  Ctl->>Ctl: AgentTokenValue.parse, a refresh token's form
  Ctl->>D: send(RefreshAgentTokens.Command)
  D->>D: allows the actor identity:agent-tokens:issue
  D->>UC: execute(command), not claimed
  UC->>UC: AgentClientReader.byClientId(clientId), outside any account
  alt no such client
    UC-->>Ctl: Refused, identity.agent_client.unknown
  end
  UC->>Rd: connectionOf(refresh, clientId), a refresh token by its hash, outside any account
  alt no token, or another client's
    UC-->>Ctl: Refused, identity.agent_token.invalid
  end
  UC->>RL: take(AGENT_REFRESHES, connection)
  alt over the limit
    UC-->>Ctl: TryLater, the time until one more fits
  end
  UC->>P: roleIn(person, account)
  alt the role no longer grants identity:agents:connect
    UC->>CS: end(account, connection, MEMBERSHIP_GONE), logged under the account
    UC-->>Ctl: Refused, identity.agent_token.invalid
  end
  UC->>St: refresh(refresh, clientId)
  St->>Repo: findByHash(hash, refresh), then lock(token), outside any account
  St->>St: its connection, read again after the lock
  alt expired, or its connection ended
    St-->>UC: Refused, identity.agent_token.invalid
  end
  alt rotated under 10 seconds ago
    St-->>UC: Refused, identity.agent_token.invalid, the connection stays
  end
  alt rotated 10 seconds ago or more
    St-->>UC: AgentTokenReused(account, connection), rolled back
    UC->>CS: end(account, connection, REFRESH_REUSED), logged under the account
    UC-->>Ctl: Refused, identity.agent_token.invalid
  end
  St->>St: token.rotate(now), AgentToken.pair(connection, now)
  St->>Repo: update(token), insert both new tokens
  St-->>UC: IssuedTokens
  UC-->>Ctl: IssuedTokens
  Ctl-->>A: 200, the tokens, Bearer, 3600
```

- The limit is taken once the token names its connection, so only a caller holding a real refresh
  token is counted, and only against its own connection; an agent refreshes about once an hour, so
  60 leaves room for retries while a loop is cut off.
- The role is read before the transaction, as the gate reads it; a role changing in between is
  caught at the next refresh, an hour later at most, and meanwhile the gate refuses every call.
- The connection is checked after the token's lock, so a disconnect racing a refresh can't leave a
  usable pair (see `application.md`).
- When a refresh's answer is lost, the agent still holds the token it sent, now rotated. Sent again
  within 10 seconds, it's refused without ending anything, and the agent has lost its tokens all the
  same. Sent later, it's taken as reuse: the connection ends as `refresh-reused`, the agent must be
  connected again, and Settings no longer lists it as connected.
- Two refreshes racing with one token wait on its lock: the second finds it rotated a moment ago and
  is refused, inside the 10 seconds' grace, without ending the connection; the agent goes on with the
  pair the first one got. A rotated token sent after the grace is taken as stolen, and the connection
  ends.
