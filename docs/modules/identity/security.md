# identity: security

Spring Security's filters, in `adapter/security/`: the only code that reads credentials. They turn them
into the actor, set in the security context as `platform`'s `ActorAuthentication`, and `platform`'s
`CallFilter` then binds `CurrentCall`. `SecurityConfig`'s chains are the API's only ones.
Spring Security's own anonymous authentication may stay on: `CallFilter` reads it as `AnonymousActor`.
Any other `Authentication` is answered 500.

```mermaid
classDiagram
  class ApiKeyFilter {
    +doFilter(request, response, chain)
  }
  class SessionFilter {
    +doFilter(request, response, chain)
  }
  class StrayApiKeyFilter {
    +doFilter(request, response, chain)
  }
  class ApiKeyHash {
    <<configuration>>
    +matches(key) Boolean
  }
  class AllowedOrigin {
    <<configuration>>
    +value String
  }
  class OAuthTokenFilter {
    +doFilter(request, response, chain)
  }
  class BearerChallenge {
    <<component>>
    +header(invalidToken) String
  }
  class SecurityConfig {
    +adminChain(http, hash) SecurityFilterChain
    +agentChain(http, tokenReader, tokenStore, challenge, clock) SecurityFilterChain
    +everythingElseChain(http, reader, store, cookie, clock) SecurityFilterChain
  }
  class SessionCookie {
    <<configuration>>
    +opened(token) String
    +cleared() String
    +valueOf(request) String?
  }
  ApiKeyFilter ..> ApiKeyHash
  SessionFilter ..> SessionReader : the active session
  SessionFilter ..> SessionStore : touch, at most hourly
  SessionFilter ..> SessionCookie : reads, refreshes
  SecurityConfig ..> ApiKeyFilter
  SecurityConfig ..> StrayApiKeyFilter
  SecurityConfig ..> SessionFilter
  SecurityConfig ..> OAuthTokenFilter
  OAuthTokenFilter ..> OAuthTokenReader : the live access token and its connection
  OAuthTokenFilter ..> OAuthTokenStore : touch, at most hourly
  OAuthTokenFilter ..> BearerChallenge : on /mcp, when refused
  BearerChallenge ..> OAuthIssuer : resourceMetadata
  SecurityConfig ..> AllowedOrigin : CORS
  SecurityConfig ..> AgentCalls : the agents' chain's paths, its CORS
```

| Credentials | Filter | Actor |
|---|---|---|
| `Lume-Api-Key`, on `/admin/...` | `ApiKeyFilter`, comparing its SHA-256 hash with `ApiKeyHash` | `AdminActor` |
| `Authorization: Bearer lume_at_...`, on `/mcp` | `OAuthTokenFilter`, finding the live access token by its hash, and its connection | `AgentActor`, with its person, account, connection and client |
| The `lume_session` cookie, or `Authorization: Bearer` with a session's token | `SessionFilter`, finding the active session by the token's hash | `PersonActor`, with its person and session |
| `Authorization: Bearer lume_at_...`, on the everything-else chain | `SessionFilter`, refusing it with a 401, `auth.required` | None |
| `Lume-Api-Key`, on the everything-else chain | `StrayApiKeyFilter`, refusing it with a 401, `auth.required` | None |
| None | | `AnonymousActor` |

- `SecurityConfig` sets three chains: `/admin/...` takes only the key; the agents' chain, `/mcp`,
  `/oauth/...` and `/.well-known/...`, takes only an agent's access token, and only on `/mcp`; and
  everything else takes a session or nothing. On `/admin/...` a missing or wrong key is refused with a 401, `auth.required`, and a
  session is ignored; on everything else, a request sending `Lume-Api-Key` is refused the same way,
  whatever the key, and the agents' chain ignores it. The chains are stateless, with no CSRF, login or
  logout, and are ordered admin, agents, everything else. The filters are built by `SecurityConfig`,
  not declared as components, so they aren't also servlet filters on every request. It also sets
  CORS, Console's on everything else and the agents' own on theirs (below), none on `/admin/...`, so
  no browser origin can call it, and the security headers, on every chain:

  | CORS | Value |
  |---|---|
  | Allowed origin | `lume.web.allowed-origin` only |
  | Credentials | Allowed, so the session cookie is sent |
  | Methods | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` |
  | Request headers | `Content-Type`, `Idempotency-Key` |
  | Exposed response headers | `Lume-Trace-Id`, `Retry-After` |
  | Preflight cached | 10 minutes |

  A request, or a preflight, from any other origin, or a preflight for a method outside the table, or
  sending only headers outside it, is refused with Spring's own 403, whose body isn't a problem
  details response: a browser doesn't let the page read it. A preflight sending some headers outside
  the table is answered with only the table's, so the browser doesn't send the request. The
  management port runs the everything-else chain too; its probes and scrapes send no `Origin`.

  | Header | Value |
  |---|---|
  | `X-Content-Type-Options` | `nosniff` |
  | `X-Frame-Options` | `DENY` |
  | `Cache-Control` | `no-store` |
  | `Referrer-Policy` | `no-referrer` |
  | `Content-Security-Policy` | `default-src 'none'; frame-ancestors 'none'` |

  These are the only ones: Spring's other defaults are off. `Cache-Control` replaces whatever a
  controller sets, so no answer is ever kept by a browser or a cache. HSTS is sent by Cloudflare, for the
  domain.
- Credentials that don't work are refused with a 401, `auth.required`, never treated as anonymous.
- `SessionFilter` runs after `StrayApiKeyFilter`. It takes the `lume_session` cookie, or else
  `Authorization: Bearer` (the scheme in any case); a value that isn't a token's form, or whose
  session isn't active, is refused with a 401, `auth.required`. When the refused token came as the
  cookie, the answer also clears it, since the browser can't: otherwise a dead cookie would refuse
  every request, signing in included, until it expired. When the session's touch is due (`isTouchDue`), it touches it
  through `SessionStore`, at most once an hour, and when that recorded the use and the token came as
  the cookie, it sets the cookie again for 30 days; a Bearer request gets no cookie. The touch writes
  to `session`, which belongs to no account, so it's not a command. `SessionCookie`, from
  `lume.web.cookie-domain`, writes and reads the cookie for the filter and the controller.
- `AllowedOrigin` comes from `lume.web.allowed-origin`, Console's origin. The API doesn't start
  unless it's one origin: `http` or `https`, a lowercase host and an optional port, with no path, so
  not `*`, a bare host or a list.
- `ApiKeyHash` comes from `lume.admin.api-key-hash`: the key's SHA-256, in lowercase hex, from the
  environment, through `lume-infra`. The API doesn't start when it's missing or isn't 64 lowercase hex
  characters. A sent key matches when the SHA-256 of its UTF-8 bytes equals it, compared in constant
  time with `MessageDigest.isEqual`.

## The agents' chain

```mermaid
sequenceDiagram
  autonumber
  participant A as Agent
  participant F as OAuthTokenFilter
  participant Rd as OAuthTokenReader
  participant St as OAuthTokenStore
  participant CF as CallFilter
  A->>F: POST /mcp, Authorization Bearer lume_at_...
  F->>F: OAuthTokenValue.parse, an access token's form
  alt missing, another form, or a session's token
    F-->>A: 401, WWW-Authenticate Bearer with resource_metadata
  end
  F->>Rd: active(value), an access token by its hash, with its connection across accounts
  alt gone, expired, or its connection ended
    F-->>A: 401, WWW-Authenticate Bearer, error invalid_token, with resource_metadata
  end
  opt the token's touch is due
    F->>St: touch(token), at most once an hour
  end
  F->>F: AgentActor(person, account, connection, client), as an ActorAuthentication
  F->>CF: the rest of the chain
```

- The chain covers `/mcp`, `/oauth/...` and `/.well-known/...`, `platform`'s `AgentCalls`. It's stateless, with no CSRF, login
  or logout, and the same security headers as the others. It never reads the `lume_session` cookie,
  so a browser's session can't call `/mcp`, and an agent's token opens nothing outside it.
- On `/mcp`, `OAuthTokenFilter` takes only `Authorization: Bearer` with an access token's form,
  `lume_at_` and 43 base64url characters (the scheme in any case), as `SessionFilter` reads it. No
  token, a session's token or a
  refresh token is refused with a 401 and `WWW-Authenticate: Bearer resource_metadata="<issuer>/.well-known/oauth-protected-resource/mcp"`,
  written by `BearerChallenge` from `OAuthIssuer.resourceMetadata`; a token that doesn't work,
  one `OAuthTokenReader.active` doesn't answer, adds `error="invalid_token"`
  (`Bearer error="invalid_token", resource_metadata="..."`). The body is the API's own problem, `auth.required`. That header is how an
  agent finds lume's sign-in (RFC 9728, the MCP specification's authorization).
- Whether the person may still use their agent, by role and membership, isn't the filter's question:
  the gate answers it on every call (see `application.md`), and the agent's next refresh ends the
  connection when they no longer may.
- A live token's use is recorded through `OAuthTokenStore.touch` when `isTouchDue`: its first use,
  then at most once an hour. The touch writes to `oauth_token`, which belongs to no account, so it's
  not a command, as a session's isn't.
- `/oauth/...` and `/.well-known/...` take no credentials: the filter lets them through as the
  `AnonymousActor`, whatever they send, `Lume-Api-Key` included. The token and revocation endpoints read their token from the
  form, not from the header.
- CORS, on this chain, lets any origin call `/mcp`, `/oauth/token`, `/oauth/register`,
  `/oauth/revoke` and `/.well-known/...` (`AgentCalls.OPEN_TO_ANY_ORIGIN`), without credentials, so an agent running in a browser, such
  as the MCP Inspector, can connect. `/oauth/authorize` is a page the browser opens, not a call, and
  needs none: it and any other path under `/oauth/...` answer no CORS headers, so no browser origin
  can read them. A preflight for a method outside the table, or sending only headers outside it, is
  refused with Spring's own 403, as on everything else.

  | CORS | Value |
  |---|---|
  | Allowed origin | Any (`*`) |
  | Credentials | Not allowed, so no cookie is ever sent |
  | Methods | `GET`, `POST`, `DELETE`, `OPTIONS` |
  | Request headers | `Authorization`, `Content-Type`, `Mcp-Method`, `Mcp-Name`, `MCP-Protocol-Version` |
  | Exposed response headers | `WWW-Authenticate`, `Retry-After`, `Lume-Trace-Id` |
  | Preflight cached | 10 minutes |

- `SessionFilter`, on the everything-else chain, refuses an `Authorization: Bearer` with an agent's
  token's form with a 401, `auth.required`, without looking it up: an agent works only through
  `/mcp`.
