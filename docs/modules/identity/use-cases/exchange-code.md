# Exchange an authorization code

## What it does

The agent, back at its redirect URI with the code, exchanges it for its first tokens: an access
token for an hour and a refresh token for 30 days. lume checks the code is the agent's own, unused,
inside its minute, sent with the redirect URI it was started with, and that the verifier meets the
challenge (PKCE). A code sent a second time means someone else may hold it: the connection it opened
ends, and the exchange is refused (RFC 6749, 4.1.2).

## Who

`identity:oauth-tokens:issue`, held by the `AnonymousActor`: the code is the credential, checked by
the use case.

## The endpoint

`POST /oauth/token`, form-encoded, with `grant_type=authorization_code`, `code`, `redirect_uri`,
`client_id`, `code_verifier` and, if sent, `resource`, which is optional, as decided, and must be
`<issuer>/mcp` when sent. Every parameter is in the body: one in the URL's query is `invalid_request`,
naming it, so the code and verifier never sit in a URL. A parameter sent empty is as one not sent (RFC 6749, 3.2). It answers 200
with `access_token`, `token_type`, `expires_in` and `refresh_token`.

## The command

Not claimed: it names no account. It writes no customer row unless the code was reused, when ending
the connection is logged under the connection's account, as its writing transaction opens.

```mermaid
classDiagram
  class ExchangeCode {
    <<CommandUseCase>>
    +permission OAUTH_TOKENS_ISSUE
    +execute(Command) IssuedTokens
  }
  class ExchangeCode_Command {
    +Token code
    +String clientId
    +String redirectUri
    +CodeVerifier verifier
    +String? resource
  }
  ExchangeCode ..> ExchangeCode_Command
  ExchangeCode ..> IssuedTokens
  ExchangeCode --> OAuthClientReader
  ExchangeCode --> AuthorizationStore
  ExchangeCode --> ConnectionStore
  ExchangeCode --> OAuthIssuer
```

## Refusals

| Status | `error` | Code | When |
|---|---|---|---|
| 400 | `invalid_request` | `identity.oauth_request.invalid` | A parameter missing, any parameter sent twice, or any in the URL's query; checked before the code's form |
| 400 | `unsupported_grant_type` | `identity.oauth_request.grant_type_unsupported` | A `grant_type` other than `authorization_code`; `refresh_token` too, until [Refresh tokens](refresh-tokens.md) is built |
| 400 | `invalid_request` | `identity.oauth_request.invalid` | A `code_verifier` that isn't 43 to 128 of RFC 7636's characters |
| 400 | `invalid_target` | `identity.oauth_request.resource_invalid` | A `resource` other than `<issuer>/mcp` |
| 401 | `invalid_client` | `identity.oauth_client.unknown` | A `client_id` no client has |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | A code that isn't a token's form, or no authorization has it |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | Its minute is up |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | Another client's code, or a redirect URI that isn't the one it started with, character for character (RFC 6749, 4.1.3) |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | The verifier doesn't meet the challenge |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | Its connection was disconnected meanwhile |
| 400 | `invalid_grant` | `identity.oauth_code.invalid` | It was exchanged already; its connection ends |

All the `invalid_grant` ones get the same answer, so an agent can't tell them apart. Of the checks on
the code, a code already exchanged is found first: a second exchange that passes the request's own
checks (its parameters, a known client, no other `resource`) ends the connection whoever sends it.

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant Ctl as OAuthController
  participant D as Dispatcher
  participant UC as ExchangeCode
  participant St as AuthorizationStore
  participant CS as ConnectionStore
  participant Repo as Repositories
  A->>Ctl: POST /oauth/token, grant_type authorization_code
  Ctl->>Ctl: the parameters, grant_type, Token.parse(code), CodeVerifier.of
  Ctl->>D: send(ExchangeCode.Command)
  D->>D: allows the actor identity:oauth-tokens:issue
  D->>UC: execute(command), not claimed
  alt a resource other than <issuer>/mcp
    UC-->>Ctl: Refused, identity.oauth_request.resource_invalid
  end
  UC->>UC: OAuthClientReader.byClientId(clientId), outside any account
  alt no such client
    UC-->>Ctl: Refused, identity.oauth_client.unknown
  end
  UC->>St: redeem(code, clientId, redirectUri, verifier)
  St->>Repo: lockByCodeHash(the code's hash), outside any account
  alt none
    St-->>UC: Refused, identity.oauth_code.invalid
  end
  St->>Repo: findAcrossAccounts(its connection), after the lock
  alt none
    St-->>UC: Refused, identity.oauth_code.invalid
  end
  St->>St: authorization.redeem(connection, clientId, redirectUri, verifier, now)
  alt used already
    St-->>UC: OAuthCodeReused(account, connection), rolled back
    UC->>CS: end(account, connection, REFRESH_REUSED), logged under the account
    UC-->>Ctl: Refused, identity.oauth_code.invalid
  end
  alt any other check fails, an ended connection's included
    St-->>UC: Refused, identity.oauth_code.invalid
  end
  St->>St: OAuthToken.pair(connection, now)
  St->>Repo: update(authorization), insert both tokens
  St-->>UC: IssuedTokens
  UC-->>Ctl: IssuedTokens
  Ctl-->>A: 200, the tokens, Bearer, 3600
```
