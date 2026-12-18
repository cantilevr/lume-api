# Register a client

## What it does

An agent that doesn't publish a client ID metadata document registers itself (RFC 7591, dynamic
client registration): its name and redirect URIs. lume answers a new `client_id`, which the agent
then sends to `/oauth/authorize`. Registration is open, with no initial access token, since any MCP
client may connect; what limits it is the client registrations' limit, 100 an hour from one IP, which
the use case takes itself through `platform`'s `RateLimits.take(CLIENT_REGISTRATIONS, ...)`, keyed by
the caller's address. The client holds no secret.

## Who

`identity:oauth-clients:register`, held by the `AnonymousActor`.

## The endpoint

`POST /oauth/register`, JSON: `redirect_uris`, and optionally `client_name`,
`token_endpoint_auth_method`, `grant_types` and `response_types`. It answers 201 with the client (see
`web.md`).

## The command

Outside any account: neither claimed nor logged.

```mermaid
classDiagram
  class RegisterClient {
    <<CommandUseCase>>
    +permission OAUTH_CLIENTS_REGISTER
    +execute(Command) OAuthClient
  }
  class RegisterClient_Command {
    +ClientName? name
    +List~RedirectUri~ redirectUris
    +String? caller
  }
  RegisterClient ..> RegisterClient_Command
  RegisterClient --> RateLimits
  RegisterClient --> OAuthClientStore
```

## Refusals

| Status | `error` | Code | When |
|---|---|---|---|
| 400 | `invalid_redirect_uri` | `identity.oauth_client.redirect_invalid` | A redirect URI that isn't `https`, or `http` on a loopback host, or has a fragment, or is over 2,000 characters |
| 400 | `invalid_client_metadata` | `identity.oauth_client.redirects_too_many` | No redirect URI, or more than 10 |
| 400 | `invalid_client_metadata` | `identity.oauth_client.name_invalid` | A name over 100 characters, or with control characters |
| 400 | `invalid_client_metadata` | `identity.oauth_client.auth_method_unsupported` | A `token_endpoint_auth_method` other than `none`, or a grant or response type lume doesn't offer |
| 429 | `temporarily_unavailable`, with `Retry-After` | `request.too_many` | Over 100 registrations in the last hour from the caller's address |

## The flow

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant Ctl as OAuthController
  participant D as Dispatcher
  participant UC as RegisterClient
  participant RL as RateLimits
  participant St as OAuthClientStore
  participant Repo as OAuthClientRepository
  A->>Ctl: POST /oauth/register
  Ctl->>Ctl: Fields: each redirect URI, the name, the method and types
  alt any refused
    Ctl-->>A: 400 invalid_redirect_uri or invalid_client_metadata
  end
  Ctl->>D: send(RegisterClient.Command), with the caller's address as the limits read it
  D->>D: allows the actor identity:oauth-clients:register
  D->>UC: execute(command), not claimed
  UC->>RL: take(CLIENT_REGISTRATIONS, the caller's address)
  alt over 100 in the hour
    UC-->>Ctl: TryLater, request.too_many
    Ctl-->>A: 429 temporarily_unavailable, with Retry-After
  end
  UC->>St: register(name, redirectUris)
  St->>St: OAuthClient.register, its client_id lume-client- and a UUIDv7, its name or its first redirect host
  St->>Repo: insert(client), outside any account
  St-->>UC: the client
  UC-->>Ctl: the client
  Ctl-->>A: 201, client_id, client_id_issued_at, client_name, redirect_uris, none, the grant and response types
```
