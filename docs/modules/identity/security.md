# identity: security

Spring Security's filters, in `adapter/security/`: the only code that reads credentials. They turn them
into the actor, set in the security context as `platform`'s `ActorAuthentication`, and `platform`'s
`CallFilter` then binds `CurrentCall`. `SecurityConfig`'s chains replace `platform`'s fallback chain.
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
  class ApiKeyHash {
    <<configuration>>
    +ByteArray value
  }
  class SecurityConfig {
    +chains() SecurityFilterChain
  }
  ApiKeyFilter ..> ApiKeyHash
  SessionFilter ..> SessionReader : the active session
  SessionFilter ..> SessionStore : touch, at most hourly
  SecurityConfig ..> ApiKeyFilter
  SecurityConfig ..> SessionFilter
```

| Credentials | Filter | Actor |
|---|---|---|
| `X-Api-Key`, on `/admin/...` | `ApiKeyFilter`, comparing its SHA-256 hash with `ApiKeyHash` | `AdminActor` |
| The `lume_session` cookie, or `Authorization: Bearer` | `SessionFilter`, finding the active session by the token's hash | `PersonActor`, with its person and session |
| None | | `AnonymousActor` |

- `SecurityConfig` sets two chains: `/admin/...` takes only the key, and everything else takes a session
  or nothing. It also sets CORS and the security headers:

  | CORS | Value |
  |---|---|
  | Allowed origin | `lume.web.allowed-origin` only |
  | Credentials | Allowed, so the session cookie is sent |
  | Methods | `GET`, `POST`, `PUT`, `PATCH`, `DELETE` |
  | Request headers | `Content-Type`, `Idempotency-Key` |
  | Exposed response headers | `Lume-Trace-Id`, `Retry-After` |
  | Preflight cached | 10 minutes |

  | Header | Value |
  |---|---|
  | `X-Content-Type-Options` | `nosniff` |
  | `X-Frame-Options` | `DENY` |
  | `Cache-Control` | `no-store` |
  | `Referrer-Policy` | `no-referrer` |
  | `Content-Security-Policy` | `default-src 'none'; frame-ancestors 'none'` |

  HSTS is sent by Cloudflare, for the domain.
- Credentials that don't work are refused with a 401, `auth.required`, never treated as anonymous.
- `SessionFilter` touches the session through `SessionStore` at most once an hour, and refreshes the
  cookie when it does. The touch writes to `session`, which belongs to no account, so it's not a
  command.
- `ApiKeyHash` comes from `lume.admin.api-key-hash`: the key's SHA-256, in lowercase hex, from the
  environment, through `lume-infra`.
